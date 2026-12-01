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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class GreeIpRecoveredEvent(
    val deviceId: String,
    val oldIp: String,
    val newIp: String,
    val protocolVersion: String? = null
)

data class GreeUndecryptableHit(
    val ip: String,
    val port: Int = GreeDriver.GREE_PORT,
    val hasTag: Boolean,
    val cid: String?,
    val envelopeKeys: List<String>,
    val errorSummary: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

private data class RebindResult(
    val address: String,
    val mac: String,
    val key: String,
    val version: GreeProtocolVersion,
    val firmwareVer: String?
)

@Singleton
class GreeDriver @Inject constructor(
    private val udpTransport: UdpTransport,
    private val protocolV1: GreeProtocolV1,
    private val protocolV2: GreeProtocolV2,
    private val credentialStore: CredentialStore
) : DeviceDriver {

    override val id: String = DRIVER_ID
    override val displayName: String = "AC Gree WiFi"
    override val description: String =
        "Kontrol lokal AC Gree via UDP port 7000 (auto-deteksi V1 AES-ECB & V2 AES-GCM)."
    override val supportedTypes: Set<DeviceType> = setOf(DeviceType.AC)
    override val isImplemented: Boolean = true
    override val pairingHint: String =
        "Pastikan AC Gree dan HP berada di jaringan WiFi 2.4 GHz yang sama. Protokol V1/V2 dan kunci AES dipairing otomatis."

    private val resolvedIpCache = ConcurrentHashMap<String, String>()
    private val resolvedProtocolCache = ConcurrentHashMap<String, GreeProtocolVersion>()
    private val reportedColsCache = ConcurrentHashMap<String, Set<String>>()
    private val lastRecoveryAttemptMs = ConcurrentHashMap<String, Long>()

    private val _ipRecoveredEvents = MutableSharedFlow<GreeIpRecoveredEvent>(extraBufferCapacity = 8)
    val ipRecoveredEvents: SharedFlow<GreeIpRecoveredEvent> = _ipRecoveredEvents.asSharedFlow()

    private val _undecryptableHits = MutableStateFlow<List<GreeUndecryptableHit>>(emptyList())
    val undecryptableHits: StateFlow<List<GreeUndecryptableHit>> = _undecryptableHits.asStateFlow()

    fun clearUndecryptableHits() {
        _undecryptableHits.value = emptyList()
    }

    override fun discover(): Flow<DiscoveredDevice> = channelFlow {
        clearUndecryptableHits()
        val seenMacs = ConcurrentHashMap.newKeySet<String>()
        val scanPayload = GreeProtocolCodec.SCAN_REQUEST_JSON.toByteArray(Charsets.UTF_8)

        fun handlePacket(sourceIp: String, rawText: String) {
            when (val decoded = GreeProtocolCodec.decodeScanResponse(rawText, GreeProtocolMode.AUTO, protocolV1, protocolV2)) {
                is GreeScanDecodeResult.Success -> {
                    val normMac = GreeProtocolCodec.normalizeMac(decoded.mac)
                    if (seenMacs.add(normMac)) {
                        val displayName = if (decoded.name.equals(decoded.mac, ignoreCase = true)) {
                            "AC Gree ($sourceIp)"
                        } else {
                            decoded.name
                        }
                        trySend(
                            DiscoveredDevice(
                                tempId = "gree_$normMac",
                                name = displayName,
                                type = DeviceType.AC,
                                driverId = id,
                                address = sourceIp,
                                macAddress = decoded.mac,
                                modelInfo = "${decoded.brand} ${decoded.model}".trim(),
                                requiresPairingInput = manualConnectFields(),
                                rawMetadata = buildMap {
                                    put(META_CID, decoded.cid)
                                    put(META_PROTOCOL, decoded.version.id)
                                    decoded.firmwareVer?.let { put(META_FIRMWARE_VER, it) }
                                }
                            )
                        )
                    }
                }
                is GreeScanDecodeResult.DecryptionFailed -> {
                    recordUndecryptableHit(
                        GreeUndecryptableHit(
                            ip = sourceIp,
                            hasTag = decoded.hasTag,
                            cid = decoded.cid,
                            envelopeKeys = decoded.envelopeKeys,
                            errorSummary = decoded.errorSummary
                        )
                    )
                }
                GreeScanDecodeResult.NotGreePacket -> Unit
            }
        }

        // Tahap 1: Broadcast UDP 255.255.255.255:7000
        udpTransport.broadcastAndCollect(
            targetHost = "255.255.255.255",
            targetPort = GREE_PORT,
            payload = scanPayload,
            timeoutMs = 2800L,
            repeatCount = 2
        ).collect { packet ->
            handlePacket(packet.sourceIp, packet.text)
        }

        // Tahap 2: Bila broadcast tidak menemukan apa pun (router memblokir broadcast),
        // lakukan sapuan unicast ke subnet /24 WiFi aktif (maks 32 paralel, timeout singkat)
        if (seenMacs.isEmpty()) {
            val wifiInfo = udpTransport.activeWifiSubnetInfo()
            if (wifiInfo != null) {
                udpTransport.sweepUdpPortOnWifi(
                    wifiInfo = wifiInfo,
                    port = GREE_PORT,
                    payload = scanPayload,
                    timeoutMs = 400L,
                    maxConcurrency = 32
                ).collect { packet ->
                    handlePacket(packet.sourceIp, packet.text)
                }
            }
        }
    }

    override suspend fun pair(d: DiscoveredDevice, input: PairingInput): Result<Device> = runCatching {
        val protocolMode = GreeProtocolMode.fromId(
            input.values[META_PROTOCOL_MODE] ?: d.rawMetadata[META_PROTOCOL_MODE]
        )
        val initialHintedVersion = GreeProtocolVersion.fromMetadata(d.rawMetadata[META_PROTOCOL])
        val manualMac = input.values["mac"]?.trim()?.takeIf { it.isNotBlank() } ?: d.macAddress

        val bindOutcome = scanAndBindWithRetries(
            address = d.address,
            fallbackMac = manualMac,
            mode = protocolMode,
            hintedVersion = initialHintedVersion,
            maxAttempts = MAX_BIND_ATTEMPTS
        ).getOrThrow()

        val deviceId = "gree_${GreeProtocolCodec.normalizeMac(bindOutcome.mac)}_${UUID.randomUUID().toString().take(6)}"
        credentialStore.saveSecret(deviceId, SECRET_KEY_AES, bindOutcome.key)
        resolvedIpCache[deviceId] = bindOutcome.address
        resolvedProtocolCache[deviceId] = bindOutcome.version

        val deviceName = input.customName?.takeIf { it.isNotBlank() } ?: d.name
        val baseDevice = Device(
            id = deviceId,
            name = deviceName,
            type = DeviceType.AC,
            driverId = id,
            roomId = input.roomId,
            address = bindOutcome.address,
            capabilities = defaultCapabilities(),
            state = DeviceState(isOnline = true, lastUpdatedMillis = System.currentTimeMillis()),
            aliases = input.aliases,
            macAddress = bindOutcome.mac,
            metadata = buildMap {
                put(META_PROTOCOL, bindOutcome.version.id)
                put(META_PROTOCOL_MODE, protocolMode.id)
                (bindOutcome.firmwareVer ?: d.rawMetadata[META_FIRMWARE_VER])?.let {
                    put(META_FIRMWARE_VER, it)
                }
                d.modelInfo?.let { put(META_MODEL, it) }
            }
        )

        val statusResult = fetchStatusInternal(
            device = baseDevice,
            address = bindOutcome.address,
            key = bindOutcome.key,
            version = bindOutcome.version,
            mode = protocolMode
        ).getOrNull()

        if (statusResult != null) {
            val (nextState, detectedCols) = statusResult
            if (detectedCols.isNotEmpty()) {
                reportedColsCache[deviceId] = detectedCols
            }
            baseDevice.copy(
                capabilities = buildCapabilities(detectedCols),
                state = nextState
            )
        } else {
            baseDevice
        }
    }

    override suspend fun execute(device: Device, command: Command): Result<Unit> = runCatching {
        val initialAddress = activeAddressFor(device)
        val mode = GreeProtocolMode.fromId(device.metadata[META_PROTOCOL_MODE])
        val initialVersion = activeVersionFor(device, mode)
        val savedKey = credentialStore.getSecret(device.id, SECRET_KEY_AES)

        if (savedKey != null) {
            val firstTry = sendCommandOrRefresh(
                device = device,
                command = command,
                address = initialAddress,
                key = savedKey,
                version = initialVersion,
                mode = mode
            )
            if (firstTry.isSuccess) return@runCatching
        }

        // Gagal atau kunci belum tersedia: lakukan bind ulang otomatis satu kali
        val rebound = rebindDeviceOnce(device, initialAddress, mode, initialVersion).getOrThrow()
        sendCommandOrRefresh(
            device = device,
            command = command,
            address = rebound.address,
            key = rebound.key,
            version = rebound.version,
            mode = mode
        ).getOrThrow()
    }

    override fun observeState(device: Device): Flow<DeviceState> = flow {
        while (currentCoroutineContext().isActive) {
            val address = activeAddressFor(device)
            val mode = GreeProtocolMode.fromId(device.metadata[META_PROTOCOL_MODE])
            val version = activeVersionFor(device, mode)
            var key = credentialStore.getSecret(device.id, SECRET_KEY_AES)

            var statusAttempt = if (key != null) {
                fetchStatusInternal(device, address, key, version, mode)
            } else {
                Result.failure(IllegalStateException("Kunci AES perangkat belum tersedia"))
            }

            if (statusAttempt.isFailure) {
                val recovered = maybeRecoverIpByMac(device, address)
                val targetAddress = recovered?.address ?: address
                val targetVersion = recovered?.version ?: version

                if (recovered != null || key == null) {
                    if (key == null) {
                        val rebind = scanAndBindWithRetries(
                            address = targetAddress,
                            fallbackMac = device.macAddress,
                            mode = mode,
                            hintedVersion = targetVersion,
                            maxAttempts = 2
                        ).getOrNull()
                        if (rebind != null) {
                            credentialStore.saveSecret(device.id, SECRET_KEY_AES, rebind.key)
                            resolvedProtocolCache[device.id] = rebind.version
                            key = rebind.key
                        }
                    }
                    if (key != null) {
                        statusAttempt = fetchStatusInternal(device, targetAddress, key, targetVersion, mode)
                        if (statusAttempt.isFailure && recovered != null) {
                            // IP baru ditemukan tetapi perlu bind ulang kunci sesi
                            val rebind = scanAndBindWithRetries(
                                address = targetAddress,
                                fallbackMac = device.macAddress,
                                mode = mode,
                                hintedVersion = targetVersion,
                                maxAttempts = 2
                            ).getOrNull()
                            if (rebind != null) {
                                credentialStore.saveSecret(device.id, SECRET_KEY_AES, rebind.key)
                                resolvedProtocolCache[device.id] = rebind.version
                                statusAttempt = fetchStatusInternal(device, rebind.address, rebind.key, rebind.version, mode)
                            }
                        }
                    }
                }
            }

            statusAttempt.onSuccess { (nextState, cols) ->
                if (cols.isNotEmpty()) {
                    reportedColsCache[device.id] = cols
                }
                emit(nextState)
            }.onFailure {
                emit(device.state.copy(isOnline = false))
            }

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
        ),
        PairingField(
            key = META_PROTOCOL_MODE,
            label = "Protokol Gree (auto / v1 / v2)",
            hint = "auto",
            defaultValue = "auto",
            required = false
        )
    )

    override fun expectedCapabilities(existing: Device): List<Capability>? {
        val cachedCols = reportedColsCache[existing.id]
        val persistedCols = existing.state.extra[EXTRA_REPORTED_COLS]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            .orEmpty()
        val effectiveCols = cachedCols ?: persistedCols
        val targetCaps = buildCapabilities(effectiveCols)
        return if (targetCaps != existing.capabilities) targetCaps else null
    }

    suspend fun scanAndBindOnceForDiagnostics(
        address: String,
        fallbackMac: String?,
        mode: GreeProtocolMode = GreeProtocolMode.AUTO,
        hintedVersion: GreeProtocolVersion? = null
    ): Result<Pair<GreeProtocolVersion, String>> {
        val res = scanAndBindWithRetries(
            address = address,
            fallbackMac = fallbackMac,
            mode = mode,
            hintedVersion = hintedVersion,
            maxAttempts = MAX_BIND_ATTEMPTS
        )
        return res.map { it.version to it.key }
    }

    suspend fun readStatusOnceForDiagnostics(
        address: String,
        mac: String,
        key: String,
        version: GreeProtocolVersion
    ): Result<Map<String, Int>> = runCatching {
        val proto = GreeProtocolCodec.protocolFor(version, protocolV1, protocolV2)
        val payload = GreeProtocolCodec.buildStatusMessageJson(mac, key, STATUS_COLS, proto)
        val packet = sendUdpPreferWifi(address, payload.toByteArray(Charsets.UTF_8), 2500L).getOrThrow()
        val decoded = GreeProtocolCodec.decodePackResponse(
            rawJson = packet.text,
            key = key,
            isGeneric = false,
            mode = GreeProtocolMode.AUTO,
            hintedVersion = version,
            v1 = protocolV1,
            v2 = protocolV2
        ).getOrThrow()
        GreeProtocolCodec.parseColsAndDat(decoded.payload)
    }

    private suspend fun sendCommandOrRefresh(
        device: Device,
        command: Command,
        address: String,
        key: String,
        version: GreeProtocolVersion,
        mode: GreeProtocolMode
    ): Result<Unit> = runCatching {
        if (command is Command.RefreshState) {
            fetchStatusInternal(device, address, key, version, mode).getOrThrow()
            return@runCatching
        }

        val mac = device.macAddress ?: error("MAC perangkat AC Gree tidak tersedia.")
        val (opts, params) = mapCommandToParams(command)
        val proto = GreeProtocolCodec.protocolFor(version, protocolV1, protocolV2)
        val envelope = GreeProtocolCodec.buildCommandMessageJson(mac, key, opts, params, proto)

        val response = sendUdpPreferWifi(address, envelope.toByteArray(Charsets.UTF_8), 3000L).getOrThrow()
        val decoded = GreeProtocolCodec.decodePackResponse(
            rawJson = response.text,
            key = key,
            isGeneric = false,
            mode = mode,
            hintedVersion = version,
            v1 = protocolV1,
            v2 = protocolV2
        ).getOrThrow()

        resolvedProtocolCache[device.id] = decoded.version
        val resultCode = decoded.payload["r"]?.jsonPrimitive?.intOrNull ?: 200
        if (resultCode != 200) {
            error("AC Gree menolak perintah (kode=$resultCode)")
        }
    }

    private suspend fun rebindDeviceOnce(
        device: Device,
        currentAddress: String,
        mode: GreeProtocolMode,
        hintedVersion: GreeProtocolVersion
    ): Result<RebindResult> {
        val directAttempt = scanAndBindWithRetries(
            address = currentAddress,
            fallbackMac = device.macAddress,
            mode = mode,
            hintedVersion = hintedVersion,
            maxAttempts = MAX_BIND_ATTEMPTS
        )
        if (directAttempt.isSuccess) {
            val rebound = directAttempt.getOrThrow()
            credentialStore.saveSecret(device.id, SECRET_KEY_AES, rebound.key)
            resolvedIpCache[device.id] = rebound.address
            resolvedProtocolCache[device.id] = rebound.version
            return Result.success(rebound)
        }

        // Jika IP lama tidak merespons, cari IP baru berdasar MAC lalu bind ulang
        val recovered = maybeRecoverIpByMac(device, currentAddress, force = true)
            ?: return directAttempt

        val recoveredBind = scanAndBindWithRetries(
            address = recovered.address,
            fallbackMac = device.macAddress,
            mode = mode,
            hintedVersion = recovered.version,
            maxAttempts = MAX_BIND_ATTEMPTS
        ).getOrThrow()

        credentialStore.saveSecret(device.id, SECRET_KEY_AES, recoveredBind.key)
        resolvedIpCache[device.id] = recoveredBind.address
        resolvedProtocolCache[device.id] = recoveredBind.version
        return Result.success(recoveredBind)
    }

    /**
     * Melakukan scan lalu bind secara langsung tanpa jeda (sejumlah modul Gree hanya membuka
     * jendela bind sesaat setelah menerima paket scan), diulang hingga [maxAttempts] kali.
     */
    private suspend fun scanAndBindWithRetries(
        address: String,
        fallbackMac: String?,
        mode: GreeProtocolMode,
        hintedVersion: GreeProtocolVersion?,
        maxAttempts: Int
    ): Result<RebindResult> {
        var lastError: Throwable = IllegalStateException("Gagal melakukan bind AC Gree.")
        val scanBytes = GreeProtocolCodec.SCAN_REQUEST_JSON.toByteArray(Charsets.UTF_8)

        for (attempt in 1..maxAttempts) {
            val attemptResult = runCatching {
                val scanPacket = sendUdpPreferWifi(address, scanBytes, 1500L).getOrNull()
                val scanDecoded = scanPacket?.let { pkt ->
                    GreeProtocolCodec.decodeScanResponse(pkt.text, mode, protocolV1, protocolV2)
                }

                val resolvedMac: String
                val candidateVersions: List<GreeProtocolVersion>
                var firmwareVer: String? = null

                when (scanDecoded) {
                    is GreeScanDecodeResult.Success -> {
                        resolvedMac = scanDecoded.mac
                        firmwareVer = scanDecoded.firmwareVer
                        candidateVersions = when (mode) {
                            GreeProtocolMode.V1 -> listOf(GreeProtocolVersion.V1)
                            GreeProtocolMode.V2 -> listOf(GreeProtocolVersion.V2)
                            GreeProtocolMode.AUTO -> listOf(scanDecoded.version) +
                                listOf(GreeProtocolVersion.V2, GreeProtocolVersion.V1).filter { it != scanDecoded.version }
                        }
                    }
                    is GreeScanDecodeResult.DecryptionFailed -> {
                        resolvedMac = fallbackMac ?: scanDecoded.cid
                            ?: error("MAC AC Gree di $address tidak tersedia (${scanDecoded.errorSummary}).")
                        candidateVersions = GreeProtocolCodec.candidateVersions(
                            hasTag = scanDecoded.hasTag,
                            mode = mode,
                            hintedVersion = hintedVersion
                        )
                    }
                    else -> {
                        resolvedMac = fallbackMac
                            ?: error("AC Gree di $address tidak merespons scan dan MAC belum diisi.")
                        candidateVersions = GreeProtocolCodec.candidateVersions(
                            hasTag = false,
                            mode = mode,
                            hintedVersion = hintedVersion
                        )
                    }
                }

                var bindSuccess: RebindResult? = null
                var bindError: Throwable? = null
                for (ver in candidateVersions) {
                    val proto = GreeProtocolCodec.protocolFor(ver, protocolV1, protocolV2)
                    val bindMsg = GreeProtocolCodec.buildBindMessageJson(resolvedMac, proto)
                    val tryBind = runCatching {
                        // Kirim bind seketika setelah scan tanpa jeda
                        val respPacket = sendUdpPreferWifi(address, bindMsg.toByteArray(Charsets.UTF_8), 2500L)
                            .getOrThrow()
                        val decoded = GreeProtocolCodec.decodePackResponse(
                            rawJson = respPacket.text,
                            key = null,
                            isGeneric = true,
                            mode = mode,
                            hintedVersion = ver,
                            v1 = protocolV1,
                            v2 = protocolV2
                        ).getOrThrow()

                        val deviceKey = decoded.payload["key"]?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.isNotBlank() }
                            ?: error("Kunci AES kosong pada respons bind AC Gree.")
                        RebindResult(
                            address = address,
                            mac = resolvedMac,
                            key = deviceKey,
                            version = decoded.version,
                            firmwareVer = firmwareVer
                        )
                    }
                    if (tryBind.isSuccess) {
                        bindSuccess = tryBind.getOrThrow()
                        break
                    } else {
                        bindError = tryBind.exceptionOrNull()
                    }
                }

                bindSuccess ?: throw (bindError ?: IllegalStateException("Respons bind tidak valid."))
            }

            if (attemptResult.isSuccess) {
                return attemptResult
            }
            lastError = attemptResult.exceptionOrNull() ?: lastError
            if (attempt < maxAttempts) {
                delay(300L)
            }
        }

        return Result.failure(lastError)
    }

    private suspend fun fetchStatusInternal(
        device: Device,
        address: String,
        key: String,
        version: GreeProtocolVersion,
        mode: GreeProtocolMode
    ): Result<Pair<DeviceState, Set<String>>> = runCatching {
        val mac = device.macAddress ?: error("MAC tidak tersedia")
        val proto = GreeProtocolCodec.protocolFor(version, protocolV1, protocolV2)
        val envelope = GreeProtocolCodec.buildStatusMessageJson(mac, key, STATUS_COLS, proto)

        val packet = sendUdpPreferWifi(address, envelope.toByteArray(Charsets.UTF_8), 2800L).getOrThrow()
        val decoded = GreeProtocolCodec.decodePackResponse(
            rawJson = packet.text,
            key = key,
            isGeneric = false,
            mode = mode,
            hintedVersion = version,
            v1 = protocolV1,
            v2 = protocolV2
        ).getOrThrow()

        resolvedProtocolCache[device.id] = decoded.version
        val values = GreeProtocolCodec.parseColsAndDat(decoded.payload)

        val temSenRaw = values["TemSen"]
        val currentRoomTemp = temSenRaw?.let { if (it > 40) (it - 40).toFloat() else it.toFloat() }

        val reportedOptionalCols = buildSet {
            values["Lig"]?.takeIf { it in 0..1 }?.let { add("Lig") }
            values["Tur"]?.takeIf { it in 0..1 }?.let { add("Tur") }
            values["Quiet"]?.takeIf { it in 0..2 }?.let { add("Quiet") }
            values["SwUpDn"]?.takeIf { it in 0..11 }?.let { add("SwUpDn") }
        }

        val updatedExtra = if (reportedOptionalCols.isNotEmpty()) {
            device.state.extra + (EXTRA_REPORTED_COLS to reportedOptionalCols.sorted().joinToString(","))
        } else {
            device.state.extra
        }

        val nextState = device.state.copy(
            isOn = values["Pow"]?.let { it == 1 } ?: device.state.isOn,
            targetTemp = values["SetTem"] ?: device.state.targetTemp,
            currentTemp = currentRoomTemp ?: device.state.currentTemp,
            mode = values["Mod"]?.let { intToMode(it) } ?: device.state.mode,
            fanSpeed = values["WdSpd"]?.let { intToFanSpeed(it) } ?: device.state.fanSpeed,
            displayLightOn = values["Lig"]?.takeIf { it in 0..1 }?.let { it == 1 } ?: device.state.displayLightOn,
            isTurbo = values["Tur"]?.takeIf { it in 0..1 }?.let { it == 1 } ?: device.state.isTurbo,
            isQuiet = values["Quiet"]?.takeIf { it in 0..2 }?.let { it > 0 } ?: device.state.isQuiet,
            verticalSwing = values["SwUpDn"]?.takeIf { it in 0..11 }?.let { intToVerticalSwing(it) }
                ?: device.state.verticalSwing,
            isOnline = true,
            lastUpdatedMillis = System.currentTimeMillis(),
            extra = updatedExtra
        )
        nextState to reportedOptionalCols
    }

    private data class RecoveredEndpoint(
        val address: String,
        val version: GreeProtocolVersion
    )

    private suspend fun maybeRecoverIpByMac(
        device: Device,
        currentAddress: String,
        force: Boolean = false
    ): RecoveredEndpoint? {
        val targetMacRaw = device.macAddress?.takeIf { it.isNotBlank() } ?: return null
        val targetMac = GreeProtocolCodec.normalizeMac(targetMacRaw)
        val now = System.currentTimeMillis()
        val lastAttempt = lastRecoveryAttemptMs[device.id] ?: 0L
        if (!force && now - lastAttempt < 20_000L) {
            return null
        }
        lastRecoveryAttemptMs[device.id] = now

        val mode = GreeProtocolMode.fromId(device.metadata[META_PROTOCOL_MODE])
        val scanPayload = GreeProtocolCodec.SCAN_REQUEST_JSON.toByteArray(Charsets.UTF_8)

        var matched: RecoveredEndpoint? = null
        udpTransport.broadcastAndCollect(
            targetHost = "255.255.255.255",
            targetPort = GREE_PORT,
            payload = scanPayload,
            timeoutMs = 1800L,
            repeatCount = 1
        ).collect { pkt ->
            if (matched != null) return@collect
            val decoded = GreeProtocolCodec.decodeScanResponse(pkt.text, mode, protocolV1, protocolV2)
            if (decoded is GreeScanDecodeResult.Success) {
                val foundMac = GreeProtocolCodec.normalizeMac(decoded.mac)
                val foundCid = GreeProtocolCodec.normalizeMac(decoded.cid)
                if (foundMac == targetMac || foundCid == targetMac) {
                    matched = RecoveredEndpoint(pkt.sourceIp, decoded.version)
                }
            }
        }

        if (matched == null) {
            val wifiInfo = udpTransport.activeWifiSubnetInfo()
            if (wifiInfo != null) {
                udpTransport.sweepUdpPortOnWifi(
                    wifiInfo = wifiInfo,
                    port = GREE_PORT,
                    payload = scanPayload,
                    timeoutMs = 350L,
                    maxConcurrency = 32
                ).collect { pkt ->
                    if (matched != null) return@collect
                    val decoded = GreeProtocolCodec.decodeScanResponse(pkt.text, mode, protocolV1, protocolV2)
                    if (decoded is GreeScanDecodeResult.Success) {
                        val foundMac = GreeProtocolCodec.normalizeMac(decoded.mac)
                        val foundCid = GreeProtocolCodec.normalizeMac(decoded.cid)
                        if (foundMac == targetMac || foundCid == targetMac) {
                            matched = RecoveredEndpoint(pkt.sourceIp, decoded.version)
                        }
                    }
                }
            }
        }

        val resolved = matched ?: return null
        resolvedProtocolCache[device.id] = resolved.version
        if (resolved.address != currentAddress) {
            resolvedIpCache[device.id] = resolved.address
            _ipRecoveredEvents.tryEmit(
                GreeIpRecoveredEvent(
                    deviceId = device.id,
                    oldIp = currentAddress,
                    newIp = resolved.address,
                    protocolVersion = resolved.version.id
                )
            )
        }
        return resolved
    }

    private suspend fun sendUdpPreferWifi(
        host: String,
        payload: ByteArray,
        timeoutMs: Long
    ) = udpTransport.strictWifiNetwork()?.let { wifiNet ->
        udpTransport.sendAndReceiveOnWifi(wifiNet, host, GREE_PORT, payload, timeoutMs)
    } ?: udpTransport.sendAndReceive(host, GREE_PORT, payload, timeoutMs)

    private fun activeAddressFor(device: Device): String =
        resolvedIpCache[device.id] ?: device.address

    private fun activeVersionFor(device: Device, mode: GreeProtocolMode): GreeProtocolVersion =
        when (mode) {
            GreeProtocolMode.V1 -> GreeProtocolVersion.V1
            GreeProtocolMode.V2 -> GreeProtocolVersion.V2
            GreeProtocolMode.AUTO ->
                resolvedProtocolCache[device.id]
                    ?: GreeProtocolVersion.fromMetadata(device.metadata[META_PROTOCOL])
                    ?: GreeProtocolVersion.V1
        }

    private fun recordUndecryptableHit(hit: GreeUndecryptableHit) {
        _undecryptableHits.update { existing ->
            val filtered = existing.filterNot { it.ip == hit.ip }
            filtered + hit
        }
    }

    private fun mapCommandToParams(command: Command): Pair<List<String>, List<Int>> {
        return when (command) {
            is Command.SetPower -> listOf("Pow") to listOf(if (command.on) 1 else 0)
            is Command.SetTemperature -> listOf("TemUn", "SetTem") to listOf(0, command.celsius.coerceIn(16, 30))
            is Command.SetMode -> listOf("Mod") to listOf(modeToInt(command.mode))
            is Command.SetFanSpeed -> listOf("WdSpd") to listOf(fanSpeedToInt(command.speed))
            is Command.SetDisplayLight -> listOf("Lig") to listOf(if (command.on) 1 else 0)
            is Command.SetTurbo -> listOf("Tur") to listOf(if (command.on) 1 else 0)
            is Command.SetQuiet -> listOf("Quiet") to listOf(if (command.on) 1 else 0)
            is Command.SetVerticalSwing -> listOf("SwUpDn") to listOf(verticalSwingToInt(command.mode))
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

    private fun verticalSwingToInt(mode: String): Int = when (mode.lowercase().trim()) {
        "mati", "default", "off" -> 0
        "penuh", "ayun penuh", "full" -> 1
        "atas", "top" -> 2
        "tengah-atas" -> 3
        "tengah", "middle" -> 4
        "tengah-bawah" -> 5
        "bawah", "bottom" -> 6
        else -> 0
    }

    private fun intToVerticalSwing(code: Int): String = when (code) {
        0 -> "Mati"
        1 -> "Penuh"
        2 -> "Atas"
        3 -> "Tengah-Atas"
        4 -> "Tengah"
        5 -> "Tengah-Bawah"
        6 -> "Bawah"
        7, 8, 9, 10, 11 -> "Penuh"
        else -> "Mati"
    }

    private fun defaultCapabilities(): List<Capability> = listOf(
        Capability.OnOff,
        Capability.Temperature(min = 16, max = 30, step = 1),
        Capability.Mode(options = listOf("Auto", "Cool", "Dry", "Fan", "Heat")),
        Capability.FanSpeed(options = listOf("Auto", "Low", "Medium-Low", "Medium", "Medium-High", "High"))
    )

    private fun buildCapabilities(reportedOptionalCols: Set<String>): List<Capability> {
        val list = defaultCapabilities().toMutableList()
        if ("Lig" in reportedOptionalCols) list += Capability.DisplayLight
        if ("Tur" in reportedOptionalCols) list += Capability.TurboMode
        if ("Quiet" in reportedOptionalCols) list += Capability.QuietMode
        if ("SwUpDn" in reportedOptionalCols) list += Capability.VerticalSwing()
        return list
    }

    companion object {
        const val DRIVER_ID = "gree_ac"
        const val GREE_PORT = 7000
        const val SECRET_KEY_AES = "gree_aes_key"
        const val MAX_BIND_ATTEMPTS = 3

        const val META_PROTOCOL = "protocol"
        const val META_PROTOCOL_MODE = "protocol_mode"
        const val META_FIRMWARE_VER = "ver"
        const val META_MODEL = "model"
        const val META_CID = "cid"
        const val EXTRA_REPORTED_COLS = "gree_reported_cols"

        val STATUS_COLS = listOf(
            "Pow",
            "Mod",
            "SetTem",
            "WdSpd",
            "TemSen",
            "TemUn",
            "Lig",
            "Tur",
            "Quiet",
            "SwUpDn"
        )

        fun formatUndecryptableReport(hit: GreeUndecryptableHit): String = buildString {
            appendLine("=== Laporan Deteksi AC Gree (Protokol Belum Cocok) ===")
            appendLine("IP Perangkat: ${hit.ip}:${hit.port}")
            appendLine("CID: ${hit.cid ?: "tidak tersedia"}")
            appendLine("Memiliki field 'tag' (indikasi V2 GCM): ${if (hit.hasTag) "Ya" else "Tidak"}")
            appendLine("Field amplop UDP: ${hit.envelopeKeys.joinToString(", ").ifBlank { "-" }}")
            appendLine("Ringkasan galat dekripsi: ${hit.errorSummary}")
            appendLine("Catatan: Tidak ada kunci, sandi, atau token yang disertakan dalam laporan ini.")
        }
    }
}
