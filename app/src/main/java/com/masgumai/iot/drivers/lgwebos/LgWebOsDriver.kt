package com.masgumai.iot.drivers.lgwebos

import com.masgumai.iot.core.driver.DeviceDriver
import com.masgumai.iot.core.driver.DiscoveredDevice
import com.masgumai.iot.core.driver.PairingField
import com.masgumai.iot.core.driver.PairingInput
import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceState
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.security.CredentialStore
import com.masgumai.iot.transport.HttpTransport
import com.masgumai.iot.transport.UdpTransport
import com.masgumai.iot.transport.WebSocketSession
import com.masgumai.iot.transport.WebSocketTransport
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LgWebOsDriver @Inject constructor(
    private val udpTransport: UdpTransport,
    private val httpTransport: HttpTransport,
    private val webSocketTransport: WebSocketTransport,
    private val credentialStore: CredentialStore
) : DeviceDriver {

    override val id: String = DRIVER_ID
    override val displayName: String = "Smart TV LG webOS"
    override val description: String =
        "Kontrol lokal LG webOS via SSDP + WebSocket SSAP (ws:3000 / wss:3001) serta Wake-on-LAN."
    override val supportedTypes: Set<DeviceType> = setOf(DeviceType.TV)
    override val isImplemented: Boolean = true
    override val pairingHint: String =
        "1. Saat pairing, tekan 'Terima/Accept' di layar TV LG.\n" +
            "2. Untuk menyalakan TV dari kondisi mati (Wake-on-LAN), aktifkan di TV: Pengaturan > Umum > Perangkat > Perangkat Eksternal > Pengendali TV > 'Nyalakan lewat WiFi' (atau 'Mobile TV On'), lalu masukkan alamat MAC TV."

    private val messageCounter = AtomicInteger(1)

    override fun discover(): Flow<DiscoveredDevice> = flow {
        val seenIps = mutableSetOf<String>()
        val ssdpRequest = buildString {
            append("M-SEARCH * HTTP/1.1\r\n")
            append("HOST: 239.255.255.250:1900\r\n")
            append("MAN: \"ssdp:discover\"\r\n")
            append("MX: 2\r\n")
            append("ST: urn:lge-com:service:webos-second-screen:1\r\n")
            append("\r\n")
        }.toByteArray(Charsets.UTF_8)

        udpTransport.broadcastAndCollect(
            targetHost = "239.255.255.250",
            targetPort = 1900,
            payload = ssdpRequest,
            timeoutMs = 3800L,
            repeatCount = 2
        ).collect { packet ->
            val headers = parseSsdpHeaders(packet.text)
            val server = headers["server"].orEmpty()
            val st = headers["st"].orEmpty()
            val usn = headers["usn"].orEmpty()
            val isLgWebOs = st.contains("webos-second-screen", ignoreCase = true) ||
                server.contains("webos", ignoreCase = true) ||
                usn.contains("lge-com", ignoreCase = true)

            if (isLgWebOs && packet.sourceIp.isNotBlank() && seenIps.add(packet.sourceIp)) {
                val location = headers["location"]
                val details = if (!location.isNullOrBlank()) fetchDeviceXmlDetails(location) else null
                emit(
                    DiscoveredDevice(
                        tempId = "lg_${packet.sourceIp}",
                        name = details?.friendlyName ?: "LG webOS TV (${packet.sourceIp})",
                        type = DeviceType.TV,
                        driverId = id,
                        address = packet.sourceIp,
                        macAddress = details?.macAddress,
                        modelInfo = details?.modelName ?: "LG webOS",
                        requiresPairingInput = manualConnectFields(),
                        rawMetadata = buildMap {
                            location?.let { put("ssdp_location", it) }
                            headers["usn"]?.let { put("usn", it) }
                        }
                    )
                )
            }
        }
    }

    override suspend fun pair(d: DiscoveredDevice, input: PairingInput): Result<Device> = runCatching {
        val macInput = input.values["mac"]?.trim()?.takeIf { it.isNotBlank() } ?: d.macAddress
        val session = connectSsapSession(d.address).getOrThrow()
        try {
            val clientKey = registerWithTv(session, existingClientKey = null)
            val deviceId = "lg_${d.address.replace(".", "_")}_${UUID.randomUUID().toString().take(6)}"
            credentialStore.saveSecret(deviceId, SECRET_CLIENT_KEY, clientKey)
            if (!macInput.isNullOrBlank()) {
                credentialStore.saveSecret(deviceId, SECRET_MAC_ADDRESS, macInput)
            }

            val customName = input.customName?.takeIf { it.isNotBlank() } ?: d.name
            val inputs = fetchInputList(session).ifEmpty { DEFAULT_INPUT_SOURCES }
            val audioStatus = fetchAudioStatus(session)

            Device(
                id = deviceId,
                name = customName,
                type = DeviceType.TV,
                driverId = id,
                roomId = input.roomId,
                address = d.address,
                capabilities = listOf(
                    Capability.OnOff,
                    Capability.Volume,
                    Capability.InputSource(options = inputs)
                ),
                state = DeviceState(
                    isOn = true,
                    volume = audioStatus?.first ?: 15,
                    isMuted = audioStatus?.second ?: false,
                    inputSource = inputs.firstOrNull(),
                    isOnline = true,
                    lastUpdatedMillis = System.currentTimeMillis()
                ),
                aliases = input.aliases,
                macAddress = macInput,
                metadata = buildMap {
                    put("wol_hint", "Aktifkan 'Nyalakan lewat WiFi' di pengaturan TV LG")
                    d.modelInfo?.let { put("model", it) }
                }
            )
        } finally {
            session.close()
        }
    }

    override suspend fun execute(device: Device, command: Command): Result<Unit> = runCatching {
        if (command is Command.SetPower && command.on) {
            val mac = device.macAddress
                ?: credentialStore.getSecret(device.id, SECRET_MAC_ADDRESS)
                ?: error("Alamat MAC TV belum disimpan. Tambahkan MAC di detail perangkat dan aktifkan 'Nyalakan lewat WiFi' di TV LG.")
            udpTransport.sendWakeOnLan(mac).getOrThrow()
            return@runCatching
        }

        val clientKey = credentialStore.getSecret(device.id, SECRET_CLIENT_KEY)
            ?: error("Client-key TV LG belum tersimpan. Silakan pairing ulang perangkat ini.")

        val session = connectSsapSession(device.address).getOrThrow()
        try {
            val newKey = registerWithTv(session, clientKey)
            if (newKey != clientKey && newKey.isNotBlank()) {
                credentialStore.saveSecret(device.id, SECRET_CLIENT_KEY, newKey)
            }

            when (command) {
                is Command.SetPower -> {
                    // command.on == false ditangani di sini
                    sendSsapRequest(session, "ssap://system/turnOff")
                }
                Command.VolumeUp -> sendSsapRequest(session, "ssap://audio/volumeUp")
                Command.VolumeDown -> sendSsapRequest(session, "ssap://audio/volumeDown")
                is Command.SetVolume -> sendSsapRequest(
                    session,
                    "ssap://audio/setVolume",
                    JSONObject().put("volume", command.level.coerceIn(0, 100))
                )
                is Command.SetMute -> sendSsapRequest(
                    session,
                    "ssap://audio/setMute",
                    JSONObject().put("mute", command.muted)
                )
                is Command.SetInputSource -> sendSsapRequest(
                    session,
                    "ssap://tv/switchInput",
                    JSONObject().put("inputId", command.source)
                )
                Command.RefreshState -> {
                    fetchAudioStatus(session)
                }
                else -> error("Perintah ${command.describeId()} tidak didukung oleh driver LG webOS.")
            }
        } finally {
            session.close()
        }
    }

    override fun observeState(device: Device): Flow<DeviceState> = flow {
        val clientKey = credentialStore.getSecret(device.id, SECRET_CLIENT_KEY)
        if (clientKey == null) {
            emit(device.state.copy(isOnline = false))
            return@flow
        }

        while (currentCoroutineContext().isActive) {
            val polledState = runCatching {
                val session = connectSsapSession(device.address).getOrThrow()
                try {
                    registerWithTv(session, clientKey)
                    val audio = fetchAudioStatus(session)
                    device.state.copy(
                        isOn = true,
                        isOnline = true,
                        volume = audio?.first ?: device.state.volume,
                        isMuted = audio?.second ?: device.state.isMuted,
                        lastUpdatedMillis = System.currentTimeMillis()
                    )
                } finally {
                    session.close()
                }
            }.getOrElse {
                device.state.copy(
                    isOnline = false,
                    isOn = false,
                    lastUpdatedMillis = System.currentTimeMillis()
                )
            }
            emit(polledState)
            delay(15000L)
        }
    }

    override fun requiresSecurityConfirmation(command: Command): Boolean = false

    override fun manualConnectFields(): List<PairingField> = listOf(
        PairingField(
            key = "mac",
            label = "Alamat MAC TV (untuk Wake-on-LAN)",
            hint = "Contoh: AA:BB:CC:DD:EE:FF",
            required = false
        )
    )

    private suspend fun connectSsapSession(ip: String): Result<WebSocketSession> {
        val wsAttempt = webSocketTransport.connect(
            url = "ws://$ip:3000",
            trustSelfSignedLocalCert = false,
            connectTimeoutMs = 3500L
        )
        if (wsAttempt.isSuccess) return wsAttempt

        return webSocketTransport.connect(
            url = "wss://$ip:3001",
            trustSelfSignedLocalCert = true,
            connectTimeoutMs = 4500L
        )
    }

    private suspend fun registerWithTv(
        session: WebSocketSession,
        existingClientKey: String?
    ): String {
        val reqId = "reg_${messageCounter.getAndIncrement()}"
        val payload = JSONObject().apply {
            put("forcePairing", false)
            put("pairingType", "PROMPT")
            if (!existingClientKey.isNullOrBlank()) {
                put("client-key", existingClientKey)
            }
            put("manifest", buildRegistrationManifest())
        }
        val registerMsg = JSONObject().apply {
            put("type", "register")
            put("id", reqId)
            put("payload", payload)
        }.toString()

        require(session.send(registerMsg)) { "Gagal mengirim pesan registrasi ke TV LG." }

        val timeoutMs = if (existingClientKey.isNullOrBlank()) 25000L else 5000L
        return withTimeout(timeoutMs) {
            var resolvedKey: String? = null
            while (resolvedKey == null) {
                val raw = session.incoming.first()
                val json = JSONObject(raw)
                val msgId = json.optString("id")
                val msgType = json.optString("type")
                if (msgId == reqId) {
                    when (msgType) {
                        "registered" -> {
                            resolvedKey = json.optJSONObject("payload")?.optString("client-key").orEmpty()
                            if (resolvedKey.isBlank()) {
                                resolvedKey = existingClientKey.orEmpty()
                            }
                        }
                        "error" -> {
                            error(json.optString("error", "Pairing ditolak oleh TV LG"))
                        }
                    }
                }
            }
            resolvedKey
        }
    }

    private suspend fun sendSsapRequest(
        session: WebSocketSession,
        uri: String,
        payload: JSONObject? = null
    ): JSONObject {
        val reqId = "req_${messageCounter.getAndIncrement()}"
        val reqObj = JSONObject().apply {
            put("id", reqId)
            put("type", "request")
            put("uri", uri)
            if (payload != null) {
                put("payload", payload)
            }
        }
        require(session.send(reqObj.toString())) { "Gagal mengirim perintah SSAP ke $uri" }

        return withTimeout(4500L) {
            var resultObj: JSONObject? = null
            while (resultObj == null) {
                val raw = session.incoming.first()
                val json = JSONObject(raw)
                if (json.optString("id") == reqId) {
                    if (json.optString("type") == "error") {
                        error(json.optString("error", "Perintah SSAP gagal"))
                    }
                    resultObj = json
                }
            }
            resultObj
        }
    }

    private suspend fun fetchAudioStatus(session: WebSocketSession): Pair<Int, Boolean>? {
        return runCatching {
            val resp = sendSsapRequest(session, "ssap://audio/getStatus")
            val payload = resp.optJSONObject("payload") ?: return null
            val volume = payload.optInt("volume", 15)
            val muted = payload.optBoolean("mute", false)
            volume to muted
        }.getOrNull()
    }

    private suspend fun fetchInputList(session: WebSocketSession): List<String> {
        return runCatching {
            val resp = sendSsapRequest(session, "ssap://tv/getExternalInputList")
            val devices = resp.optJSONObject("payload")?.optJSONArray("devices") ?: JSONArray()
            buildList {
                for (i in 0 until devices.length()) {
                    val item = devices.optJSONObject(i) ?: continue
                    val inputId = item.optString("id")
                    if (inputId.isNotBlank()) add(inputId)
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchDeviceXmlDetails(locationUrl: String): SsdpDeviceDetails? {
        return runCatching {
            val body = httpTransport.get(locationUrl).getOrNull()?.body ?: return null
            val friendlyName = Regex("<friendlyName>(.*?)</friendlyName>", RegexOption.IGNORE_CASE)
                .find(body)?.groupValues?.getOrNull(1)?.trim()
            val modelName = Regex("<modelName>(.*?)</modelName>", RegexOption.IGNORE_CASE)
                .find(body)?.groupValues?.getOrNull(1)?.trim()
            val mac = Regex("<macAddress>(.*?)</macAddress>", RegexOption.IGNORE_CASE)
                .find(body)?.groupValues?.getOrNull(1)?.trim()
            SsdpDeviceDetails(friendlyName, modelName, mac)
        }.getOrNull()
    }

    private fun parseSsdpHeaders(raw: String): Map<String, String> {
        return raw.lines()
            .drop(1)
            .mapNotNull { line ->
                val idx = line.indexOf(':')
                if (idx <= 0) null
                else line.substring(0, idx).trim().lowercase() to line.substring(idx + 1).trim()
            }
            .toMap()
    }

    private fun buildRegistrationManifest(): JSONObject {
        val permissions = JSONArray(
            listOf(
                "LAUNCH",
                "LAUNCH_WEBAPP",
                "APP_TO_APP",
                "CONTROL_AUDIO",
                "CONTROL_INPUT_MEDIA_PLAYBACK",
                "CONTROL_POWER",
                "READ_INSTALLED_APPS",
                "READ_CURRENT_CHANNEL",
                "READ_INPUT_DEVICE_LIST",
                "CONTROL_INPUT_TV",
                "WRITE_NOTIFICATION_TOAST"
            )
        )
        return JSONObject().apply {
            put("manifestVersion", 1)
            put("permissions", permissions)
        }
    }

    private data class SsdpDeviceDetails(
        val friendlyName: String?,
        val modelName: String?,
        val macAddress: String?
    )

    companion object {
        const val DRIVER_ID = "lg_webos"
        const val SECRET_CLIENT_KEY = "lg_client_key"
        const val SECRET_MAC_ADDRESS = "lg_mac_address"
        val DEFAULT_INPUT_SOURCES = listOf("HDMI_1", "HDMI_2", "HDMI_3", "AV_1")
    }
}
