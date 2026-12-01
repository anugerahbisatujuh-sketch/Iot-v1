package com.masgumai.iot.drivers.lgwebos

import com.masgumai.iot.core.driver.DeviceDriver
import com.masgumai.iot.core.driver.DiscoveredDevice
import com.masgumai.iot.core.driver.PairingField
import com.masgumai.iot.core.driver.PairingInput
import com.masgumai.iot.core.driver.PersistentRemoteDriver
import com.masgumai.iot.core.driver.RemoteSessionStatus
import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceState
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.core.model.RemoteKey
import com.masgumai.iot.core.model.TvApp
import com.masgumai.iot.security.CredentialStore
import com.masgumai.iot.transport.HttpTransport
import com.masgumai.iot.transport.MdnsDiscoveryService
import com.masgumai.iot.transport.SsdpParser
import com.masgumai.iot.transport.SsdpTvVendor
import com.masgumai.iot.transport.UdpTransport
import com.masgumai.iot.transport.WebSocketSession
import com.masgumai.iot.transport.WebSocketTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

data class TvIpRecoveredEvent(
    val deviceId: String,
    val oldIp: String,
    val newIp: String
)

private class PersistentTvHandle(
    var address: String,
    var ssapSession: WebSocketSession? = null,
    var pointerSession: WebSocketSession? = null,
    var loopJob: Job? = null,
    val mutex: Mutex = Mutex(),
    val statusFlow: MutableStateFlow<RemoteSessionStatus> = MutableStateFlow(RemoteSessionStatus.Idle)
)

@Singleton
class LgWebOsDriver @Inject constructor(
    private val udpTransport: UdpTransport,
    private val httpTransport: HttpTransport,
    private val webSocketTransport: WebSocketTransport,
    private val mdnsDiscoveryService: MdnsDiscoveryService,
    private val credentialStore: CredentialStore
) : DeviceDriver, PersistentRemoteDriver {

    override val id: String = DRIVER_ID
    override val displayName: String = "Smart TV LG webOS"
    override val description: String =
        "Kontrol lokal LG webOS via SSDP/mDNS + WebSocket SSAP & Pointer Input Socket serta Wake-on-LAN."
    override val supportedTypes: Set<DeviceType> = setOf(DeviceType.TV)
    override val isImplemented: Boolean = true
    override val pairingHint: String =
        "1. Saat pairing, tekan 'Terima/Accept' di layar TV LG.\n" +
            "2. Untuk menyalakan TV dari kondisi mati (Wake-on-LAN), aktifkan di TV: Pengaturan > Umum > Perangkat > Perangkat Eksternal > Pengendali TV > 'Nyalakan lewat WiFi' (atau 'Mobile TV On'), lalu masukkan alamat MAC TV."

    private val driverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val messageCounter = AtomicInteger(1)
    private val activeHandles = ConcurrentHashMap<String, PersistentTvHandle>()
    private val resolvedIpCache = ConcurrentHashMap<String, String>()
    private val lastRecoveryAttemptMs = ConcurrentHashMap<String, Long>()

    private val _ipRecoveredEvents = MutableSharedFlow<TvIpRecoveredEvent>(extraBufferCapacity = 8)
    val ipRecoveredEvents: SharedFlow<TvIpRecoveredEvent> = _ipRecoveredEvents.asSharedFlow()

    override fun discover(): Flow<DiscoveredDevice> = callbackFlow {
        val seenIps = ConcurrentHashMap.newKeySet<String>()

        val ssdpFlow = udpTransport.broadcastAndCollect(
            targetHost = SsdpParser.SSDP_MULTICAST_HOST,
            targetPort = SsdpParser.SSDP_MULTICAST_PORT,
            payloads = listOf(
                SsdpParser.buildMSearchPayload(SsdpParser.LG_WEBOS_ST, mxSeconds = 2),
                SsdpParser.buildMSearchPayload("ssdp:all", mxSeconds = 2)
            ),
            timeoutMs = 5500L,
            repeatCount = 2
        )

        val mdnsLgFlow = merge(
            mdnsDiscoveryService.discoverService("_lge-smart-tv._tcp."),
            mdnsDiscoveryService.discoverService("_webos._tcp.")
        ).catch { /* mDNS bersifat opsional sebagai pelengkap SSDP */ }

        val ssdpJob = launch {
            ssdpFlow.collect { packet ->
                val parsed = SsdpParser.parseSsdpResponse(packet.sourceIp, packet.text) ?: return@collect
                if (parsed.vendor == SsdpTvVendor.LG_WEBOS &&
                    parsed.sourceIp.isNotBlank() &&
                    seenIps.add(parsed.sourceIp)
                ) {
                    val xmlDetails = parsed.location?.let { fetchDeviceXmlDetails(it) }
                    val resolvedUuid = parsed.uuid ?: xmlDetails?.udnUuid
                    trySend(
                        DiscoveredDevice(
                            tempId = "lg_${resolvedUuid ?: parsed.sourceIp}",
                            name = xmlDetails?.friendlyName ?: "LG webOS TV (${parsed.sourceIp})",
                            type = DeviceType.TV,
                            driverId = id,
                            address = parsed.sourceIp,
                            macAddress = xmlDetails?.macAddress,
                            modelInfo = xmlDetails?.modelName ?: "LG webOS",
                            requiresPairingInput = manualConnectFields(),
                            rawMetadata = buildMap {
                                parsed.location?.let { put("ssdp_location", it) }
                                if (parsed.usn.isNotBlank()) put("usn", parsed.usn)
                                resolvedUuid?.let { put(META_SSDP_UUID, it) }
                            }
                        )
                    )
                }
            }
        }

        val mdnsJob = launch {
            mdnsLgFlow.collect { host ->
                if (host.ip.isNotBlank() && seenIps.add(host.ip)) {
                    trySend(
                        DiscoveredDevice(
                            tempId = "lg_mdns_${host.ip}",
                            name = host.name,
                            type = DeviceType.TV,
                            driverId = id,
                            address = host.ip,
                            modelInfo = "LG webOS (mDNS)",
                            requiresPairingInput = manualConnectFields(),
                            rawMetadata = mapOf("mdns_service" to host.serviceType)
                        )
                    )
                }
            }
        }

        ssdpJob.join()
        mdnsJob.cancel()
        close()
        awaitClose {
            ssdpJob.cancel()
            mdnsJob.cancel()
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
                capabilities = buildTvCapabilities(inputs),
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
                    d.rawMetadata[META_SSDP_UUID]?.let { put(META_SSDP_UUID, it) }
                    d.rawMetadata["ssdp_location"]?.let { put("ssdp_location", it) }
                }
            )
        } finally {
            session.close()
        }
    }

    override fun expectedCapabilities(existing: Device): List<Capability>? {
        val existingInputs = existing.capabilities
            .filterIsInstance<Capability.InputSource>()
            .firstOrNull()?.options
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_INPUT_SOURCES
        val desired = buildTvCapabilities(existingInputs)
        val missing = desired.any { cap -> existing.capabilities.none { it::class == cap::class } }
        return if (missing) desired else null
    }

    override suspend fun execute(device: Device, command: Command): Result<Unit> = runCatching {
        if (command is Command.SetPower && command.on) {
            val mac = device.macAddress
                ?: credentialStore.getSecret(device.id, SECRET_MAC_ADDRESS)
                ?: error("Alamat MAC TV belum disimpan. Tambahkan MAC di detail perangkat dan aktifkan 'Nyalakan lewat WiFi' di TV LG.")
            udpTransport.sendWakeOnLan(mac).getOrThrow()
            return@runCatching
        }

        val handle = activeHandles[device.id]
        if (handle != null && handle.ssapSession?.isOpen == true) {
            val sentViaPersistent = runCatching {
                executeOverPersistentHandle(device, handle, command)
            }
            if (sentViaPersistent.isSuccess) {
                return@runCatching
            }
            val err = sentViaPersistent.exceptionOrNull()
            if (err != null && LgWebOsProtocol.isPermissionOrPairingError(err.message)) {
                handlePermissionDenied(device.id)
                throw IllegalStateException(LgWebOsProtocol.REPAIR_REQUIRED_MESSAGE)
            }
        }

        val targetIp = resolvedIpCache[device.id] ?: device.address
        val clientKey = credentialStore.getSecret(device.id, SECRET_CLIENT_KEY)
            ?: error(LgWebOsProtocol.REPAIR_REQUIRED_MESSAGE)

        val sessionResult = connectSsapSession(targetIp)
        val session = if (sessionResult.isSuccess) {
            sessionResult.getOrThrow()
        } else {
            val recoveredIp = attemptAutomaticIpRecovery(device)
            if (recoveredIp != null) {
                connectSsapSession(recoveredIp).getOrThrow()
            } else {
                sessionResult.getOrThrow()
            }
        }

        try {
            val newKey = try {
                registerWithTv(session, clientKey)
            } catch (e: Throwable) {
                if (LgWebOsProtocol.isPermissionOrPairingError(e.message)) {
                    handlePermissionDenied(device.id)
                    error(LgWebOsProtocol.REPAIR_REQUIRED_MESSAGE)
                }
                throw e
            }
            if (newKey != clientKey && newKey.isNotBlank()) {
                credentialStore.saveSecret(device.id, SECRET_CLIENT_KEY, newKey)
            }

            try {
                executeOverOneShotSession(session, command)
            } catch (e: Throwable) {
                if (LgWebOsProtocol.isPermissionOrPairingError(e.message)) {
                    handlePermissionDenied(device.id)
                    error(LgWebOsProtocol.REPAIR_REQUIRED_MESSAGE)
                }
                throw e
            }
        } finally {
            session.close()
        }
    }

    override fun observeState(device: Device): Flow<DeviceState> = flow {
        val clientKey = credentialStore.getSecret(device.id, SECRET_CLIENT_KEY)
        if (clientKey.isNullOrBlank()) {
            emit(device.state.copy(isOnline = false))
            return@flow
        }

        while (currentCoroutineContext().isActive) {
            val handle = activeHandles[device.id]
            // Saat layar Remote terbuka dan sesi persisten aktif, hentikan polling 15 detik
            if (handle != null) {
                val status = handle.statusFlow.value
                if (status is RemoteSessionStatus.Connected) {
                    emit(
                        device.state.copy(
                            isOn = true,
                            isOnline = true,
                            lastUpdatedMillis = System.currentTimeMillis()
                        )
                    )
                }
                delay(2000L)
                continue
            }

            val currentIp = resolvedIpCache[device.id] ?: device.address
            val polledState = runCatching {
                val session = connectSsapSession(currentIp).getOrThrow()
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
            }.getOrElse { err ->
                if (LgWebOsProtocol.isPermissionOrPairingError(err.message)) {
                    handlePermissionDenied(device.id)
                } else {
                    attemptAutomaticIpRecovery(device)
                }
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

    override fun observeRemoteSession(deviceId: String): Flow<RemoteSessionStatus> {
        val handle = activeHandles.computeIfAbsent(deviceId) { PersistentTvHandle(address = "") }
        return handle.statusFlow
    }

    override suspend fun openRemoteSession(device: Device) {
        val handle = activeHandles.computeIfAbsent(device.id) {
            PersistentTvHandle(address = resolvedIpCache[device.id] ?: device.address)
        }
        handle.address = resolvedIpCache[device.id] ?: device.address
        if (handle.loopJob?.isActive == true) return

        handle.loopJob = driverScope.launch {
            var backoffMs = 1000L
            var attempt = 0
            while (isActive && activeHandles.containsKey(device.id)) {
                val clientKey = credentialStore.getSecret(device.id, SECRET_CLIENT_KEY)
                if (clientKey.isNullOrBlank()) {
                    handle.statusFlow.value = RemoteSessionStatus.Error(
                        message = LgWebOsProtocol.REPAIR_REQUIRED_MESSAGE,
                        requiresRePairing = true
                    )
                    break
                }

                handle.statusFlow.value = if (attempt == 0) {
                    RemoteSessionStatus.Connecting
                } else {
                    RemoteSessionStatus.Reconnecting(attempt, "Menghubungkan ulang ke TV...")
                }

                val ip = resolvedIpCache[device.id] ?: handle.address.ifBlank { device.address }
                val connectOutcome = runCatching {
                    val ssap = connectSsapSession(ip).getOrThrow()
                    val newKey = try {
                        registerWithTv(ssap, clientKey)
                    } catch (e: Throwable) {
                        ssap.close()
                        throw e
                    }
                    if (newKey != clientKey && newKey.isNotBlank()) {
                        credentialStore.saveSecret(device.id, SECRET_CLIENT_KEY, newKey)
                    }
                    val pointerSocket = openPointerSocketSession(ssap)
                    handle.mutex.withLock {
                        handle.ssapSession?.close()
                        handle.pointerSession?.close()
                        handle.ssapSession = ssap
                        handle.pointerSession = pointerSocket
                    }
                    ssap to pointerSocket
                }

                if (connectOutcome.isFailure) {
                    val err = connectOutcome.exceptionOrNull()
                    if (LgWebOsProtocol.isPermissionOrPairingError(err?.message)) {
                        handlePermissionDenied(device.id)
                        handle.statusFlow.value = RemoteSessionStatus.Error(
                            message = LgWebOsProtocol.REPAIR_REQUIRED_MESSAGE,
                            requiresRePairing = true
                        )
                        break
                    }
                    // Coba pulihkan IP jika TV tidak terjangkau di IP lama
                    val recovered = attemptAutomaticIpRecovery(device)
                    if (recovered != null) {
                        handle.address = recovered
                    }
                    attempt++
                    handle.statusFlow.value = RemoteSessionStatus.Reconnecting(
                        attempt = attempt,
                        reason = err?.localizedMessage ?: "TV tidak terjangkau"
                    )
                    delay(backoffMs)
                    backoffMs = (backoffMs * 2).coerceAtMost(8000L)
                    continue
                }

                val (ssap, pointer) = connectOutcome.getOrThrow()
                backoffMs = 1000L
                attempt = 0
                handle.statusFlow.value = RemoteSessionStatus.Connected(
                    hasPointerSocket = pointer?.isOpen == true,
                    activeAddress = ip
                )

                // Pantau sesi persisten selama layar Remote terbuka tanpa polling 15 detik
                while (isActive && activeHandles.containsKey(device.id) && ssap.isOpen) {
                    if (pointer != null && !pointer.isOpen) {
                        val reopened = runCatching {
                            handle.mutex.withLock { openPointerSocketSession(ssap) }
                        }.getOrNull()
                        if (reopened != null) {
                            handle.pointerSession = reopened
                            handle.statusFlow.value = RemoteSessionStatus.Connected(
                                hasPointerSocket = true,
                                activeAddress = ip
                            )
                        }
                    }
                    delay(1000L)
                }

                handle.mutex.withLock {
                    handle.ssapSession?.close()
                    handle.pointerSession?.close()
                    handle.ssapSession = null
                    handle.pointerSession = null
                }
            }
        }
    }

    override suspend fun closeRemoteSession(deviceId: String) {
        val handle = activeHandles.remove(deviceId) ?: return
        handle.loopJob?.cancel()
        handle.mutex.withLock {
            handle.pointerSession?.close()
            handle.ssapSession?.close()
            handle.pointerSession = null
            handle.ssapSession = null
        }
        handle.statusFlow.value = RemoteSessionStatus.Idle
    }

    override suspend fun fetchInstalledApps(device: Device): Result<List<TvApp>> = runCatching {
        val handle = activeHandles[device.id]
        val activeSsap = handle?.ssapSession
        if (handle != null && activeSsap != null && activeSsap.isOpen) {
            return@runCatching handle.mutex.withLock {
                val resp = sendSsapRequest(
                    activeSsap,
                    "ssap://com.webos.applicationManager/listLaunchPoints"
                )
                LgWebOsProtocol.parseLaunchPoints(resp.optJSONObject("payload"))
            }
        }

        val clientKey = credentialStore.getSecret(device.id, SECRET_CLIENT_KEY)
            ?: error(LgWebOsProtocol.REPAIR_REQUIRED_MESSAGE)
        val ip = resolvedIpCache[device.id] ?: device.address
        val session = connectSsapSession(ip).getOrThrow()
        try {
            registerWithTv(session, clientKey)
            val resp = sendSsapRequest(session, "ssap://com.webos.applicationManager/listLaunchPoints")
            LgWebOsProtocol.parseLaunchPoints(resp.optJSONObject("payload"))
        } catch (e: Throwable) {
            if (LgWebOsProtocol.isPermissionOrPairingError(e.message)) {
                handlePermissionDenied(device.id)
                error(LgWebOsProtocol.REPAIR_REQUIRED_MESSAGE)
            }
            throw e
        } finally {
            session.close()
        }
    }

    override suspend fun rePairRemote(device: Device): Result<Unit> = runCatching {
        closeRemoteSession(device.id)
        val ip = resolvedIpCache[device.id] ?: device.address
        val session = connectSsapSession(ip).getOrThrow()
        try {
            val clientKey = registerWithTv(session, existingClientKey = null)
            credentialStore.saveSecret(device.id, SECRET_CLIENT_KEY, clientKey)
        } finally {
            session.close()
        }
        openRemoteSession(device)
    }

    private suspend fun executeOverPersistentHandle(
        device: Device,
        handle: PersistentTvHandle,
        command: Command
    ) {
        val pointer = handle.pointerSession
        if (pointer != null && pointer.isOpen) {
            when (command) {
                is Command.SendKey -> {
                    require(pointer.send(LgWebOsProtocol.formatPointerButton(command.key))) {
                        "Gagal mengirim tombol ke pointer socket"
                    }
                    return
                }
                is Command.PointerMove -> {
                    require(pointer.send(LgWebOsProtocol.formatPointerMove(command.dx, command.dy))) {
                        "Gagal menggerakkan kursor TV"
                    }
                    return
                }
                Command.PointerClick -> {
                    require(pointer.send(LgWebOsProtocol.formatPointerClick())) {
                        "Gagal mengirim klik pointer TV"
                    }
                    return
                }
                is Command.PointerScroll -> {
                    require(pointer.send(LgWebOsProtocol.formatPointerScroll(command.dx, command.dy))) {
                        "Gagal mengirim scroll pointer TV"
                    }
                    return
                }
                else -> Unit
            }
        }

        val ssap = handle.ssapSession ?: error("Sesi SSAP belum siap")
        handle.mutex.withLock {
            when (command) {
                is Command.SendKey,
                is Command.PointerMove,
                Command.PointerClick,
                is Command.PointerScroll -> {
                    val ensuredPointer = handle.pointerSession?.takeIf { it.isOpen }
                        ?: openPointerSocketSession(ssap)?.also { handle.pointerSession = it }
                    if (ensuredPointer != null) {
                        when (command) {
                            is Command.SendKey -> ensuredPointer.send(LgWebOsProtocol.formatPointerButton(command.key))
                            is Command.PointerMove -> ensuredPointer.send(LgWebOsProtocol.formatPointerMove(command.dx, command.dy))
                            Command.PointerClick -> ensuredPointer.send(LgWebOsProtocol.formatPointerClick())
                            is Command.PointerScroll -> ensuredPointer.send(LgWebOsProtocol.formatPointerScroll(command.dx, command.dy))
                            else -> Unit
                        }
                    } else {
                        executeKeyFallbackViaSsap(ssap, command)
                    }
                }
                else -> executeSsapCommand(ssap, command)
            }
        }
    }

    private suspend fun executeOverOneShotSession(session: WebSocketSession, command: Command) {
        when (command) {
            is Command.SendKey,
            is Command.PointerMove,
            Command.PointerClick,
            is Command.PointerScroll -> {
                val pointer = openPointerSocketSession(session)
                if (pointer != null) {
                    try {
                        val payload = when (command) {
                            is Command.SendKey -> LgWebOsProtocol.formatPointerButton(command.key)
                            is Command.PointerMove -> LgWebOsProtocol.formatPointerMove(command.dx, command.dy)
                            Command.PointerClick -> LgWebOsProtocol.formatPointerClick()
                            is Command.PointerScroll -> LgWebOsProtocol.formatPointerScroll(command.dx, command.dy)
                            else -> ""
                        }
                        require(pointer.send(payload)) { "Gagal mengirim perintah pointer ke TV LG" }
                    } finally {
                        pointer.close()
                    }
                } else {
                    executeKeyFallbackViaSsap(session, command)
                }
            }
            else -> executeSsapCommand(session, command)
        }
    }

    private suspend fun executeKeyFallbackViaSsap(session: WebSocketSession, command: Command) {
        when (command) {
            is Command.SendKey -> when (command.key) {
                RemoteKey.VOLUME_UP -> sendSsapRequest(session, "ssap://audio/volumeUp")
                RemoteKey.VOLUME_DOWN -> sendSsapRequest(session, "ssap://audio/volumeDown")
                RemoteKey.MUTE -> sendSsapRequest(session, "ssap://audio/setMute", JSONObject().put("mute", true))
                RemoteKey.CHANNEL_UP -> sendSsapRequest(session, "ssap://tv/channelUp")
                RemoteKey.CHANNEL_DOWN -> sendSsapRequest(session, "ssap://tv/channelDown")
                RemoteKey.PLAY -> sendSsapRequest(session, "ssap://media.controls/play")
                RemoteKey.PAUSE -> sendSsapRequest(session, "ssap://media.controls/pause")
                RemoteKey.STOP -> sendSsapRequest(session, "ssap://media.controls/stop")
                RemoteKey.REWIND -> sendSsapRequest(session, "ssap://media.controls/rewind")
                RemoteKey.FASTFORWARD -> sendSsapRequest(session, "ssap://media.controls/fastForward")
                else -> error("Pointer input socket TV LG tidak tersedia untuk tombol ${command.key.labelId}.")
            }
            else -> error("Pointer input socket TV LG tidak tersedia.")
        }
    }

    private suspend fun executeSsapCommand(session: WebSocketSession, command: Command) {
        when (command) {
            is Command.SetPower -> sendSsapRequest(session, "ssap://system/turnOff")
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
            Command.ChannelUp -> sendSsapRequest(session, "ssap://tv/channelUp")
            Command.ChannelDown -> sendSsapRequest(session, "ssap://tv/channelDown")
            is Command.Media -> sendSsapRequest(session, LgWebOsProtocol.mediaActionUri(command.action))
            is Command.LaunchApp -> sendSsapRequest(
                session,
                "ssap://system.launcher/launch",
                JSONObject().put("id", command.appId)
            )
            is Command.SendText -> sendSsapRequest(
                session,
                "ssap://com.webos.service.ime/insertText",
                JSONObject().put("text", command.text).put("replace", 0)
            )
            is Command.DeleteText -> sendSsapRequest(
                session,
                "ssap://com.webos.service.ime/deleteCharacters",
                JSONObject().put("count", command.count.coerceAtLeast(1))
            )
            Command.SendEnter -> sendSsapRequest(
                session,
                "ssap://com.webos.service.ime/sendEnterKey"
            )
            Command.RefreshState -> fetchAudioStatus(session)
            else -> error("Perintah ${command.describeId()} tidak didukung oleh driver LG webOS.")
        }
    }

    private suspend fun openPointerSocketSession(ssapSession: WebSocketSession): WebSocketSession? {
        return runCatching {
            val resp = sendSsapRequest(
                ssapSession,
                "ssap://com.webos.service.networkinput/getPointerInputSocket"
            )
            val socketPath = resp.optJSONObject("payload")?.optString("socketPath").orEmpty()
            if (socketPath.isBlank()) return null
            webSocketTransport.connect(
                url = socketPath,
                trustSelfSignedLocalCert = socketPath.startsWith("wss://"),
                connectTimeoutMs = 4000L
            ).getOrThrow()
        }.getOrNull()
    }

    private fun handlePermissionDenied(deviceId: String) {
        credentialStore.removeSecret(deviceId, SECRET_CLIENT_KEY)
    }

    private suspend fun attemptAutomaticIpRecovery(device: Device): String? {
        val targetUuid = device.metadata[META_SSDP_UUID]?.lowercase()
        val targetMac = device.macAddress?.lowercase()
        if (targetUuid.isNullOrBlank() && targetMac.isNullOrBlank()) return null

        val now = System.currentTimeMillis()
        val prev = lastRecoveryAttemptMs[device.id] ?: 0L
        if (now - prev < 25_000L) return null
        lastRecoveryAttemptMs[device.id] = now

        var recoveredIp: String? = null
        runCatching {
            udpTransport.broadcastAndCollect(
                targetHost = SsdpParser.SSDP_MULTICAST_HOST,
                targetPort = SsdpParser.SSDP_MULTICAST_PORT,
                payload = SsdpParser.buildMSearchPayload(SsdpParser.LG_WEBOS_ST, mxSeconds = 2),
                timeoutMs = 3000L,
                repeatCount = 2
            ).collect { packet ->
                if (recoveredIp != null) return@collect
                val parsed = SsdpParser.parseSsdpResponse(packet.sourceIp, packet.text) ?: return@collect
                if (parsed.vendor != SsdpTvVendor.LG_WEBOS) return@collect

                val xml = parsed.location?.let { fetchDeviceXmlDetails(it) }
                val candidateUuid = (parsed.uuid ?: xml?.udnUuid)?.lowercase()
                val candidateMac = xml?.macAddress?.lowercase()

                val uuidMatch = !targetUuid.isNullOrBlank() && candidateUuid == targetUuid
                val macMatch = !targetMac.isNullOrBlank() && candidateMac == targetMac
                if ((uuidMatch || macMatch) && packet.sourceIp.isNotBlank() && packet.sourceIp != device.address) {
                    recoveredIp = packet.sourceIp
                }
            }
        }

        val newIp = recoveredIp ?: return null
        resolvedIpCache[device.id] = newIp
        _ipRecoveredEvents.tryEmit(
            TvIpRecoveredEvent(
                deviceId = device.id,
                oldIp = device.address,
                newIp = newIp
            )
        )
        return newIp
    }

    private suspend fun connectSsapSession(ip: String): Result<WebSocketSession> {
        val wsAttempt = webSocketTransport.connect(
            url = "ws://$ip:3000",
            trustSelfSignedLocalCert = false,
            connectTimeoutMs = 3200L
        )
        if (wsAttempt.isSuccess) return wsAttempt

        return webSocketTransport.connect(
            url = "wss://$ip:3001",
            trustSelfSignedLocalCert = true,
            connectTimeoutMs = 4000L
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
            put("manifest", LgWebOsProtocol.buildRegistrationManifest())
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

    private suspend fun fetchDeviceXmlDetails(locationUrl: String): com.masgumai.iot.transport.SsdpDeviceXmlDetails? {
        return runCatching {
            val body = httpTransport.get(locationUrl).getOrNull()?.body ?: return null
            SsdpParser.parseDeviceXml(body)
        }.getOrNull()
    }

    private fun buildTvCapabilities(inputs: List<String>): List<Capability> = listOf(
        Capability.OnOff,
        Capability.Volume,
        Capability.InputSource(options = inputs),
        Capability.RemoteKeys,
        Capability.Touchpad,
        Capability.AppLauncher,
        Capability.TextInput,
        Capability.ChannelControl,
        Capability.MediaControl
    )

    companion object {
        const val DRIVER_ID = "lg_webos"
        const val SECRET_CLIENT_KEY = "lg_client_key"
        const val SECRET_MAC_ADDRESS = "lg_mac_address"
        const val META_SSDP_UUID = "ssdp_uuid"
        val DEFAULT_INPUT_SOURCES = listOf("HDMI_1", "HDMI_2", "HDMI_3", "AV_1")
    }
}
