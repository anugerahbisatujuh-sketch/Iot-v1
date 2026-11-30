package com.masgumai.iot.drivers.gree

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
import com.masgumai.iot.transport.UdpTransport
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GreeDriver @Inject constructor(
    private val udpTransport: UdpTransport,
    private val protocol: GreeProtocol,
    private val credentialStore: CredentialStore
) : DeviceDriver {

    override val id: String = DRIVER_ID
    override val displayName: String = "AC Gree WiFi"
    override val description: String = "Kontrol lokal AC Gree via UDP port 7000 dengan enkripsi AES-128-ECB."
    override val supportedTypes: Set<DeviceType> = setOf(DeviceType.AC)
    override val isImplemented: Boolean = true
    override val pairingHint: String =
        "Pastikan AC Gree dan HP berada di jaringan WiFi 2.4 GHz yang sama. Aplikasi akan melakukan bind kunci AES secara otomatis."

    override fun discover(): Flow<DiscoveredDevice> = flow {
        val seenMacs = mutableSetOf<String>()
        val scanPayload = """{"t":"scan"}""".toByteArray(Charsets.UTF_8)

        udpTransport.broadcastAndCollect(
            targetHost = "255.255.255.255",
            targetPort = GREE_PORT,
            payload = scanPayload,
            timeoutMs = 3500L,
            repeatCount = 2
        ).collect { packet ->
            val parsed = parseScanResponse(packet.sourceIp, packet.text)
            if (parsed != null && seenMacs.add(parsed.macAddress ?: parsed.address)) {
                emit(parsed)
            }
        }
    }

    override suspend fun pair(d: DiscoveredDevice, input: PairingInput): Result<Device> = runCatching {
        val resolvedDevice = if (d.macAddress.isNullOrBlank()) {
            probeSingleIp(d.address) ?: d
        } else {
            d
        }

        val mac = resolvedDevice.macAddress
            ?: error("Alamat MAC AC Gree di ${resolvedDevice.address} tidak ditemukan. Pastikan IP benar dan port 7000 dapat dijangkau.")

        val bindPackPlain = JSONObject().apply {
            put("mac", mac)
            put("t", "bind")
            put("uid", 0)
        }.toString()

        val requestJson = JSONObject().apply {
            put("cid", "app")
            put("i", 1)
            put("t", "pack")
            put("uid", 0)
            put("tcid", mac)
            put("pack", protocol.encryptGeneric(bindPackPlain))
        }.toString()

        val responsePacket = udpTransport.sendAndReceive(
            host = resolvedDevice.address,
            port = GREE_PORT,
            payload = requestJson.toByteArray(Charsets.UTF_8),
            timeoutMs = 4000L
        ).getOrThrow()

        val responseObj = JSONObject(responsePacket.text)
        val encryptedPack = responseObj.optString("pack")
        require(encryptedPack.isNotBlank()) { "Respons bind AC Gree kosong atau tidak valid." }

        val decryptedBind = JSONObject(protocol.decryptGeneric(encryptedPack))
        val deviceKey = decryptedBind.optString("key")
        require(deviceKey.isNotBlank()) { "Gagal memperoleh kunci AES perangkat AC Gree." }

        val deviceId = "gree_${mac.lowercase().replace(":", "")}_${UUID.randomUUID().toString().take(6)}"
        credentialStore.saveSecret(deviceId, SECRET_KEY_AES, deviceKey)

        val deviceName = input.customName?.takeIf { it.isNotBlank() } ?: resolvedDevice.name
        val initialDevice = Device(
            id = deviceId,
            name = deviceName,
            type = DeviceType.AC,
            driverId = id,
            roomId = input.roomId,
            address = resolvedDevice.address,
            capabilities = defaultCapabilities(),
            state = DeviceState(isOnline = true, lastUpdatedMillis = System.currentTimeMillis()),
            aliases = input.aliases,
            macAddress = mac,
            metadata = buildMap {
                put("protocol", protocol.protocolVersion)
                resolvedDevice.modelInfo?.let { put("model", it) }
            }
        )

        val initialStatus = fetchStatus(initialDevice, deviceKey).getOrNull()
        if (initialStatus != null) {
            initialDevice.copy(state = initialStatus)
        } else {
            initialDevice
        }
    }

    override suspend fun execute(device: Device, command: Command): Result<Unit> = runCatching {
        val mac = device.macAddress ?: error("MAC perangkat AC Gree tidak tersedia.")
        val key = credentialStore.getSecret(device.id, SECRET_KEY_AES)
            ?: error("Kunci enkripsi perangkat AC Gree belum tersimpan. Silakan pairing ulang.")

        if (command is Command.RefreshState) {
            fetchStatus(device, key).getOrThrow()
            return@runCatching
        }

        val (opts, params) = mapCommandToParams(command)
        val cmdPack = JSONObject().apply {
            put("opt", JSONArray(opts))
            put("p", JSONArray(params))
            put("t", "cmd")
        }.toString()

        val envelope = JSONObject().apply {
            put("cid", "app")
            put("i", 0)
            put("t", "pack")
            put("uid", 0)
            put("tcid", mac)
            put("pack", protocol.encryptWithKey(cmdPack, key))
        }.toString()

        val response = udpTransport.sendAndReceive(
            host = device.address,
            port = GREE_PORT,
            payload = envelope.toByteArray(Charsets.UTF_8),
            timeoutMs = 3500L
        ).getOrThrow()

        val respObj = JSONObject(response.text)
        val pack = respObj.optString("pack")
        if (pack.isNotBlank()) {
            val decoded = JSONObject(protocol.decryptWithKey(pack, key))
            val r = decoded.optInt("r", 200)
            if (r != 200) {
                error("AC Gree menolak perintah (kode=$r)")
            }
        }
    }

    override fun observeState(device: Device): Flow<DeviceState> = flow {
        val key = credentialStore.getSecret(device.id, SECRET_KEY_AES)
        if (key == null) {
            emit(device.state.copy(isOnline = false))
            return@flow
        }
        while (currentCoroutineContext().isActive) {
            val status = fetchStatus(device, key)
            status.onSuccess { emit(it) }
                .onFailure { emit(device.state.copy(isOnline = false)) }
            delay(8000L)
        }
    }

    override fun requiresSecurityConfirmation(command: Command): Boolean = false

    override fun manualConnectFields(): List<PairingField> = listOf(
        PairingField(
            key = "mac",
            label = "MAC Address (Opsional)",
            hint = "Kosongkan untuk deteksi otomatis dari IP",
            required = false
        )
    )

    private suspend fun probeSingleIp(ip: String): DiscoveredDevice? {
        val scanPayload = """{"t":"scan"}""".toByteArray(Charsets.UTF_8)
        val result = udpTransport.sendAndReceive(ip, GREE_PORT, scanPayload, timeoutMs = 2500L).getOrNull()
            ?: return null
        return parseScanResponse(ip, result.text)
    }

    private fun parseScanResponse(sourceIp: String, rawJson: String): DiscoveredDevice? {
        return runCatching {
            val obj = JSONObject(rawJson)
            val pack = obj.optString("pack")
            if (pack.isBlank()) return null
            val decrypted = JSONObject(protocol.decryptGeneric(pack))
            val mac = decrypted.optString("mac").ifBlank { obj.optString("cid") }
            if (mac.isBlank()) return null
            val rawName = decrypted.optString("name").ifBlank { "AC Gree" }
            val brand = decrypted.optString("brand", "Gree")
            val model = decrypted.optString("model", "WiFi AC")
            DiscoveredDevice(
                tempId = "gree_$mac",
                name = if (rawName.equals(mac, ignoreCase = true)) "AC Gree ($sourceIp)" else rawName,
                type = DeviceType.AC,
                driverId = id,
                address = sourceIp,
                macAddress = mac,
                modelInfo = "$brand $model".trim(),
                rawMetadata = mapOf("cid" to obj.optString("cid"))
            )
        }.getOrNull()
    }

    private suspend fun fetchStatus(device: Device, key: String): Result<DeviceState> = runCatching {
        val mac = device.macAddress ?: error("MAC tidak tersedia")
        val statusPack = JSONObject().apply {
            put("cols", JSONArray(listOf("Pow", "Mod", "SetTem", "WdSpd", "TemSen", "TemUn")))
            put("mac", mac)
            put("t", "status")
        }.toString()

        val envelope = JSONObject().apply {
            put("cid", "app")
            put("i", 0)
            put("t", "pack")
            put("uid", 0)
            put("tcid", mac)
            put("pack", protocol.encryptWithKey(statusPack, key))
        }.toString()

        val packet = udpTransport.sendAndReceive(
            host = device.address,
            port = GREE_PORT,
            payload = envelope.toByteArray(Charsets.UTF_8),
            timeoutMs = 3000L
        ).getOrThrow()

        val respObj = JSONObject(packet.text)
        val decrypted = JSONObject(protocol.decryptWithKey(respObj.getString("pack"), key))
        val cols = decrypted.optJSONArray("cols") ?: JSONArray()
        val dat = decrypted.optJSONArray("dat") ?: JSONArray()

        val values = mutableMapOf<String, Int>()
        for (idx in 0 until minOf(cols.length(), dat.length())) {
            values[cols.getString(idx)] = dat.optInt(idx)
        }

        val temSenRaw = values["TemSen"]
        val currentRoomTemp = temSenRaw?.let { if (it > 40) (it - 40).toFloat() else it.toFloat() }

        device.state.copy(
            isOn = values["Pow"]?.let { it == 1 } ?: device.state.isOn,
            targetTemp = values["SetTem"] ?: device.state.targetTemp,
            currentTemp = currentRoomTemp ?: device.state.currentTemp,
            mode = values["Mod"]?.let { intToMode(it) } ?: device.state.mode,
            fanSpeed = values["WdSpd"]?.let { intToFanSpeed(it) } ?: device.state.fanSpeed,
            isOnline = true,
            lastUpdatedMillis = System.currentTimeMillis()
        )
    }

    private fun mapCommandToParams(command: Command): Pair<List<String>, List<Int>> {
        return when (command) {
            is Command.SetPower -> listOf("Pow") to listOf(if (command.on) 1 else 0)
            is Command.SetTemperature -> listOf("TemUn", "SetTem") to listOf(0, command.celsius.coerceIn(16, 30))
            is Command.SetMode -> listOf("Mod") to listOf(modeToInt(command.mode))
            is Command.SetFanSpeed -> listOf("WdSpd") to listOf(fanSpeedToInt(command.speed))
            else -> error("Perintah ${command.describeId()} tidak didukung oleh driver AC Gree.")
        }
    }

    private fun modeToInt(mode: String): Int = when (mode.lowercase()) {
        "auto", "otomatis" -> 0
        "cool", "dingin" -> 1
        "dry", "kering" -> 2
        "fan", "kipas" -> 3
        "heat", "panas" -> 4
        else -> 1
    }

    private fun intToMode(code: Int): String = when (code) {
        0 -> "Auto"
        1 -> "Cool"
        2 -> "Dry"
        3 -> "Fan"
        4 -> "Heat"
        else -> "Auto"
    }

    private fun fanSpeedToInt(speed: String): Int = when (speed.lowercase()) {
        "auto", "otomatis" -> 0
        "low", "pelan", "rendah" -> 1
        "medium-low", "sedang-rendah" -> 2
        "medium", "sedang" -> 3
        "medium-high", "sedang-tinggi" -> 4
        "high", "kencang", "tinggi" -> 5
        else -> 0
    }

    private fun intToFanSpeed(code: Int): String = when (code) {
        0 -> "Auto"
        1 -> "Low"
        2 -> "Medium-Low"
        3 -> "Medium"
        4 -> "Medium-High"
        5 -> "High"
        else -> "Auto"
    }

    private fun defaultCapabilities(): List<Capability> = listOf(
        Capability.OnOff,
        Capability.Temperature(min = 16, max = 30, step = 1),
        Capability.Mode(options = listOf("Auto", "Cool", "Dry", "Fan", "Heat")),
        Capability.FanSpeed(options = listOf("Auto", "Low", "Medium-Low", "Medium", "Medium-High", "High"))
    )

    companion object {
        const val DRIVER_ID = "gree_ac"
        const val GREE_PORT = 7000
        const val SECRET_KEY_AES = "gree_aes_key"
    }
}
