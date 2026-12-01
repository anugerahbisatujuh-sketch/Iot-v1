package com.masgumai.iot.drivers.onvif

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
import com.masgumai.iot.transport.MdnsDiscoveryService
import com.masgumai.iot.transport.UdpTransport
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Driver penuh untuk kamera CCTV lokal (ONVIF WS-Discovery + SOAP WS-Security & fallback RTSP DESCRIBE).
 * Kredensial akun kamera dan URL RTSP berautentikasi hanya disimpan terenkripsi di [CredentialStore].
 */
@Singleton
class OnvifCameraDriver @Inject constructor(
    private val udpTransport: UdpTransport,
    private val httpTransport: HttpTransport,
    private val mdnsDiscoveryService: MdnsDiscoveryService,
    private val rtspProbeClient: RtspProbeClient,
    private val credentialStore: CredentialStore
) : DeviceDriver {

    override val id: String = DRIVER_ID
    override val displayName: String = "Kamera CCTV ONVIF / RTSP"
    override val description: String =
        "Deteksi otomatis ONVIF WS-Discovery (UDP 3702), mDNS _rtsp._tcp, dan port RTSP subnet lokal dengan live view Media3 TCP."
    override val supportedTypes: Set<DeviceType> = setOf(DeviceType.CAMERA)
    override val isImplemented: Boolean = true
    override val pairingHint: String =
        "Masukkan username & password akun kamera (atau path RTSP manual). Kredensial hanya disimpan terenkripsi di HP Anda."

    override fun manualConnectFields(): List<PairingField> = listOf(
        PairingField(
            key = "username",
            label = "Username Kamera",
            hint = "Contoh: admin",
            defaultValue = "admin",
            isSecret = false,
            required = false
        ),
        PairingField(
            key = "password",
            label = "Password Kamera",
            hint = "Kata sandi akun ONVIF/RTSP",
            isSecret = true,
            required = false
        ),
        PairingField(
            key = "rtsp_path",
            label = "Path RTSP Manual (Opsional)",
            hint = "Contoh: /Streaming/Channels/101 atau rtsp://...",
            isSecret = false,
            required = false
        )
    )

    override fun discover(): Flow<DiscoveredDevice> = callbackFlow {
        val seenByIp = ConcurrentHashMap<String, String>() // IP -> discoveryType ("ONVIF" / "RTSP")

        fun tryEmitCandidate(device: DiscoveredDevice, discoveryType: String) {
            val prev = seenByIp[device.address]
            if (prev == null) {
                if (seenByIp.putIfAbsent(device.address, discoveryType) == null) {
                    trySend(device)
                }
            } else if (prev != "ONVIF" && discoveryType == "ONVIF") {
                // ONVIF memiliki nama/XAddr lebih lengkap -> perbarui kandidat di UI berdasarkan IP
                seenByIp[device.address] = "ONVIF"
                trySend(device)
            }
        }

        // 1a. ONVIF WS-Discovery (239.255.255.250:3702, dn:NetworkVideoTransmitter)
        val wsDiscoveryJob = launch {
            udpTransport.broadcastAndCollect(
                targetHost = OnvifProtocol.WS_DISCOVERY_HOST,
                targetPort = OnvifProtocol.WS_DISCOVERY_PORT,
                payload = OnvifProtocol.buildWsDiscoveryProbe(),
                timeoutMs = 3800L,
                repeatCount = 2,
                bufferSize = 8192
            ).collect { packet ->
                val parsed = OnvifProtocol.parseWsDiscoveryResponse(packet.sourceIp, packet.text) ?: return@collect
                val ip = parsed.resolvedIp
                val candidateName = parsed.displayName ?: "Kamera ONVIF ($ip)"
                val details = buildList {
                    add("ONVIF")
                    parsed.hardware?.let { add(it) }
                    parsed.location?.let { add(it) }
                }.joinToString(" • ")

                tryEmitCandidate(
                    device = DiscoveredDevice(
                        tempId = "onvif_$ip",
                        name = candidateName,
                        type = DeviceType.CAMERA,
                        driverId = id,
                        address = ip,
                        modelInfo = details,
                        requiresPairingInput = manualConnectFields(),
                        rawMetadata = buildMap {
                            put(META_DISCOVERY_TYPE, "ONVIF")
                            parsed.xAddrs.firstOrNull()?.let { put(META_XADDR, it) }
                            parsed.hardware?.let { put("hardware", it) }
                            parsed.location?.let { put("location", it) }
                        }
                    ),
                    discoveryType = "ONVIF"
                )
            }
        }

        // 1b. mDNS _rtsp._tcp. (opsional bila kamera mengumumkan layanan RTSP)
        val mdnsJob = launch {
            mdnsDiscoveryService.discoverService("_rtsp._tcp.")
                .catch { /* Abaikan bila NsdManager tidak tersedia */ }
                .collect { host ->
                    if (host.ip.isNotBlank()) {
                        tryEmitCandidate(
                            device = DiscoveredDevice(
                                tempId = "rtsp_mdns_${host.ip}",
                                name = host.name.ifBlank { "Kamera RTSP (${host.ip})" },
                                type = DeviceType.CAMERA,
                                driverId = id,
                                address = host.ip,
                                modelInfo = "RTSP (mDNS) • ${host.ip}",
                                requiresPairingInput = manualConnectFields(),
                                rawMetadata = mapOf(
                                    META_DISCOVERY_TYPE to "RTSP",
                                    META_RTSP_PORT to "554"
                                )
                            ),
                            discoveryType = "RTSP"
                        )
                    }
                }
        }

        // 1c. Pemindaian port RTSP (554, 8554) khusus pada subnet /24 WiFi aktif
        val subnetScanJob = launch {
            val subnet = udpTransport.activeWifiSubnetInfo() ?: return@launch
            val semaphore = Semaphore(permits = 32)
            val ports = listOf(554, 8554)

            val jobs = (1..254).map { hostOctet ->
                val targetIp = "${subnet.subnetPrefix}.$hostOctet"
                if (targetIp == subnet.localIp) return@map null
                launch {
                    semaphore.withPermit {
                        for (port in ports) {
                            if (!isActive) break
                            val isOpen = udpTransport.isTcpPortOpenOnWifi(
                                host = targetIp,
                                port = port,
                                timeoutMs = 400,
                                wifiNetwork = subnet.network
                            )
                            if (isOpen) {
                                tryEmitCandidate(
                                    device = DiscoveredDevice(
                                        tempId = "rtsp_port_${targetIp}_$port",
                                        name = "Kamera RTSP ($targetIp)",
                                        type = DeviceType.CAMERA,
                                        driverId = id,
                                        address = targetIp,
                                        modelInfo = "RTSP terbuka (perlu pengaturan) • Port $port",
                                        requiresPairingInput = manualConnectFields(),
                                        rawMetadata = mapOf(
                                            META_DISCOVERY_TYPE to "RTSP",
                                            META_RTSP_PORT to port.toString(),
                                            "open_rtsp_only" to "true"
                                        )
                                    ),
                                    discoveryType = "RTSP"
                                )
                                break
                            }
                        }
                    }
                }
            }.filterNotNull()

            jobs.joinAll()
        }

        listOf(wsDiscoveryJob, subnetScanJob).joinAll()
        mdnsJob.cancel()
        close()
        awaitClose {
            wsDiscoveryJob.cancel()
            subnetScanJob.cancel()
            mdnsJob.cancel()
        }
    }

    override suspend fun pair(d: DiscoveredDevice, input: PairingInput): Result<Device> = runCatching {
        val username = input.values["username"]?.trim().orEmpty()
        val password = input.values["password"].orEmpty()
        val rtspPort = d.rawMetadata[META_RTSP_PORT]?.toIntOrNull() ?: 554

        // Langkah lanjutan setelah user memilih kandidat RTSP DESCRIBE yang berhasil
        val preselectedMain = input.values[KEY_SELECTED_MAIN_URL]?.trim()
        if (!preselectedMain.isNullOrBlank()) {
            val preselectedSub = input.values[KEY_SELECTED_SUB_URL]?.trim()
            return@runCatching finalizeCameraDevice(
                discovered = d,
                input = input,
                username = username,
                password = password,
                mainUrl = preselectedMain,
                subUrl = preselectedSub,
                rtspPort = rtspPort,
                discoveryMode = "RTSP"
            )
        }

        // 1. Jika pengguna mengisi path/URL RTSP manual -> uji atau simpan langsung ke CredentialStore
        val manualPath = input.values["rtsp_path"]?.trim().orEmpty()
        if (manualPath.isNotBlank()) {
            val (authUrl, sanitizedUrl) = OnvifProtocol.normalizeManualRtspUrl(
                ip = d.address,
                defaultPort = rtspPort,
                pathOrUrl = manualPath,
                username = username,
                password = password
            )
            val probe = rtspProbeClient.probeSingleUrl(
                ip = d.address,
                port = rtspPort,
                sanitizedUrl = sanitizedUrl,
                username = username,
                password = password
            )
            if (probe.statusCode == 401) {
                error("Autentikasi RTSP ditolak (401). Periksa kembali username dan password kamera.")
            }
            return@runCatching finalizeCameraDevice(
                discovered = d,
                input = input,
                username = username,
                password = password,
                mainUrl = authUrl,
                subUrl = authUrl,
                rtspPort = rtspPort,
                discoveryMode = "RTSP Manual"
            )
        }

        // 2. Coba jalur ONVIF SOAP (GetSystemDateAndTime -> GetCapabilities -> GetProfiles -> GetStreamUri)
        val onvifResult = tryPairViaOnvifSoap(d, username, password)
        if (onvifResult != null) {
            val (mainUrl, subUrl) = onvifResult
            return@runCatching finalizeCameraDevice(
                discovered = d,
                input = input,
                username = username,
                password = password,
                mainUrl = mainUrl,
                subUrl = subUrl,
                rtspPort = rtspPort,
                discoveryMode = "ONVIF"
            )
        }

        // 3. Fallback non-ONVIF: uji template RTSP umum lewat RTSP DESCRIBE
        val probeOutcomes = rtspProbeClient.probeCommonTemplates(
            ip = d.address,
            port = rtspPort,
            username = username,
            password = password
        )
        val succeeded = probeOutcomes.filter { it.success }
        if (succeeded.isNotEmpty()) {
            val candidates = succeeded.mapIndexed { idx, outcome ->
                val siblingSub = succeeded.firstOrNull {
                    it.template.isSubStream && it.sanitizedUrl != outcome.sanitizedUrl
                }?.authenticatedUrl
                RtspStreamCandidate(
                    label = "${outcome.template.label} — ${outcome.template.path}",
                    mainUrl = outcome.authenticatedUrl,
                    subUrl = if (outcome.template.isSubStream) outcome.authenticatedUrl else siblingSub,
                    sanitizedUrl = outcome.sanitizedUrl
                )
            }
            throw RtspCandidateSelectionRequiredException(candidates)
        }

        if (probeOutcomes.any { it.statusCode == 401 }) {
            error("Username atau password kamera ditolak (RTSP 401). Periksa akun kamera Anda.")
        }

        error(OnvifProtocol.FAIL_PAIRING_HELP_MESSAGE)
    }

    private suspend fun tryPairViaOnvifSoap(
        d: DiscoveredDevice,
        username: String,
        password: String
    ): Pair<String, String?>? {
        val candidateXAddrs = buildList {
            d.rawMetadata[META_XADDR]?.takeIf { it.isNotBlank() }?.let { add(it) }
            add("http://${d.address}/onvif/device_service")
            add("http://${d.address}:8000/onvif/device_service")
            add("http://${d.address}:8080/onvif/device_service")
            add("http://${d.address}:8899/onvif/device_service")
        }.distinct()

        for (deviceServiceUrl in candidateXAddrs) {
            val timeResp = postOnvifSoap(
                url = deviceServiceUrl,
                xml = OnvifProtocol.buildGetSystemDateAndTimeSoap(),
                soapAction = "http://www.onvif.org/ver10/device/wsdl/GetSystemDateAndTime"
            ).getOrNull() ?: continue

            val cameraUtcMillis = OnvifProtocol.parseSystemDateAndTimeUtcMillis(timeResp)
            val clockOffsetMillis = if (cameraUtcMillis != null) {
                cameraUtcMillis - System.currentTimeMillis()
            } else {
                0L
            }

            fun buildSecHeader(): String? = if (username.isNotBlank()) {
                OnvifProtocol.buildUsernameTokenHeader(
                    username = username,
                    password = password,
                    clockOffsetMillis = clockOffsetMillis
                )
            } else {
                null
            }

            // GetCapabilities untuk memperoleh Media XAddr (jika tersedia)
            val capResp = postOnvifSoap(
                url = deviceServiceUrl,
                xml = OnvifProtocol.buildGetCapabilitiesSoap(buildSecHeader()),
                soapAction = "http://www.onvif.org/ver10/device/wsdl/GetCapabilities"
            ).getOrNull()
            val mediaUrl = capResp?.let { OnvifProtocol.parseMediaXAddr(it) } ?: deviceServiceUrl

            val profilesResp = postOnvifSoap(
                url = mediaUrl,
                xml = OnvifProtocol.buildGetProfilesSoap(buildSecHeader()),
                soapAction = "http://www.onvif.org/ver10/media/wsdl/GetProfiles"
            ).getOrElse { err ->
                val msg = err.localizedMessage.orEmpty()
                if (msg.contains("401") || msg.contains("NotAuthorized", ignoreCase = true)) {
                    throw IllegalStateException("Autentikasi ONVIF ditolak kamera. Periksa username & password.")
                }
                return@getOrElse null
            } ?: continue

            val profiles = OnvifProtocol.parseMediaProfiles(profilesResp)
            if (profiles.isEmpty()) continue

            val mainProfile = profiles.first()
            val subProfile = if (profiles.size > 1) profiles.last() else null

            val mainUriRaw = requestStreamUri(mediaUrl, mainProfile.token, ::buildSecHeader) ?: continue
            val subUriRaw = subProfile?.let { requestStreamUri(mediaUrl, it.token, ::buildSecHeader) }

            val mainAuth = OnvifProtocol.injectRtspCredentials(mainUriRaw, username, password)
            val subAuth = subUriRaw?.let { OnvifProtocol.injectRtspCredentials(it, username, password) }
            return mainAuth to (subAuth ?: mainAuth)
        }
        return null
    }

    private suspend fun requestStreamUri(
        mediaUrl: String,
        profileToken: String,
        buildHeader: () -> String?
    ): String? {
        for (protocol in listOf("TCP", "RTSP")) {
            val resp = postOnvifSoap(
                url = mediaUrl,
                xml = OnvifProtocol.buildGetStreamUriSoap(
                    profileToken = profileToken,
                    securityHeader = buildHeader(),
                    transportProtocol = protocol
                ),
                soapAction = "http://www.onvif.org/ver10/media/wsdl/GetStreamUri"
            ).getOrNull() ?: continue
            val uri = OnvifProtocol.parseStreamUri(resp)
            if (!uri.isNullOrBlank()) return uri
        }
        return null
    }

    private suspend fun postOnvifSoap(
        url: String,
        xml: String,
        soapAction: String
    ): Result<String> {
        val soap12 = httpTransport.postXml(
            url = url,
            xmlBody = xml,
            soapAction = soapAction,
            useSoap12 = true
        )
        if (soap12.isSuccess) {
            val body = soap12.getOrThrow().body
            val fault = OnvifProtocol.parseSoapFaultMessage(body)
            if (fault != null) return Result.failure(IllegalStateException(fault))
            return Result.success(body)
        }
        val soap11 = httpTransport.postXml(
            url = url,
            xmlBody = xml,
            soapAction = soapAction,
            useSoap12 = false
        )
        return soap11.mapCatching { resp ->
            val fault = OnvifProtocol.parseSoapFaultMessage(resp.body)
            if (fault != null) error(fault)
            resp.body
        }
    }

    private fun finalizeCameraDevice(
        discovered: DiscoveredDevice,
        input: PairingInput,
        username: String,
        password: String,
        mainUrl: String,
        subUrl: String?,
        rtspPort: Int,
        discoveryMode: String
    ): Device {
        val deviceId = "cam_${discovered.address.replace(".", "_")}_${UUID.randomUUID().toString().take(6)}"
        val resolvedSub = subUrl?.takeIf { it.isNotBlank() } ?: mainUrl

        // Kredensial & URL RTSP berpassword HANYA disimpan terenkripsi di CredentialStore
        credentialStore.saveSecret(deviceId, SECRET_USERNAME, username)
        credentialStore.saveSecret(deviceId, SECRET_PASSWORD, password)
        credentialStore.saveSecret(deviceId, SECRET_RTSP_MAIN_URL, mainUrl)
        credentialStore.saveSecret(deviceId, SECRET_RTSP_SUB_URL, resolvedSub)

        // Room hanya menerima URL RTSP yang sudah dibersihkan dari username/password
        val sanitizedUrl = OnvifProtocol.stripRtspCredentials(resolvedSub)
        val customName = input.customName?.takeIf { it.isNotBlank() } ?: discovered.name

        return Device(
            id = deviceId,
            name = customName,
            type = DeviceType.CAMERA,
            driverId = id,
            roomId = input.roomId,
            address = discovered.address,
            capabilities = listOf(Capability.VideoStream(sanitizedUrl)),
            state = DeviceState(
                isOn = true,
                isStreaming = false,
                isOnline = true,
                lastUpdatedMillis = System.currentTimeMillis()
            ),
            aliases = input.aliases,
            macAddress = discovered.macAddress,
            metadata = buildMap {
                put(META_DISCOVERY_TYPE, discoveryMode)
                put(META_RTSP_PORT, rtspPort.toString())
                discovered.modelInfo?.let { put("model", it) }
                discovered.rawMetadata[META_XADDR]?.let { put(META_XADDR, it) }
            }
        )
    }

    override fun expectedCapabilities(existing: Device): List<Capability>? {
        val hasVideo = existing.capabilities.any { it is Capability.VideoStream }
        if (hasVideo) return null
        val sanitizedFallback = credentialStore.getSecret(existing.id, SECRET_RTSP_SUB_URL)
            ?.let { OnvifProtocol.stripRtspCredentials(it) }
            ?: "rtsp://${existing.address}:${existing.metadata[META_RTSP_PORT] ?: "554"}"
        return existing.capabilities + Capability.VideoStream(sanitizedFallback)
    }

    override suspend fun execute(device: Device, command: Command): Result<Unit> = runCatching {
        val reachable = checkCameraReachable(device)
        if (!reachable) {
            error("Kamera ${device.name} (${device.address}) tidak terjangkau di jaringan WiFi lokal.")
        }
    }

    override fun observeState(device: Device): Flow<DeviceState> = flow {
        while (currentCoroutineContext().isActive) {
            val online = checkCameraReachable(device)
            emit(
                device.state.copy(
                    isOnline = online,
                    isOn = online,
                    lastUpdatedMillis = System.currentTimeMillis()
                )
            )
            delay(15_000L)
        }
    }

    override fun requiresSecurityConfirmation(command: Command): Boolean = false

    fun resolveStreamUrls(device: Device): Pair<String?, String?> {
        val subUrl = credentialStore.getSecret(device.id, SECRET_RTSP_SUB_URL)
        val mainUrl = credentialStore.getSecret(device.id, SECRET_RTSP_MAIN_URL)
        if (!subUrl.isNullOrBlank() || !mainUrl.isNullOrBlank()) {
            return (subUrl ?: mainUrl) to (mainUrl ?: subUrl)
        }
        val capUrl = device.capabilities.filterIsInstance<Capability.VideoStream>().firstOrNull()?.url
        return capUrl to capUrl
    }

    private fun checkCameraReachable(device: Device): Boolean {
        val wifiNet = udpTransport.strictWifiNetwork() ?: return false
        val mainOrCapUrl = credentialStore.getSecret(device.id, SECRET_RTSP_SUB_URL)
            ?: device.capabilities.filterIsInstance<Capability.VideoStream>().firstOrNull()?.url
        val hostPort = mainOrCapUrl?.let { OnvifProtocol.extractHostAndPortFromRtsp(it) }
        val host = hostPort?.first ?: device.address
        val rtspPort = hostPort?.second ?: device.metadata[META_RTSP_PORT]?.toIntOrNull() ?: 554
        return udpTransport.isTcpPortOpenOnWifi(host, rtspPort, timeoutMs = 1000, wifiNetwork = wifiNet) ||
            udpTransport.isTcpPortOpenOnWifi(device.address, 80, timeoutMs = 800, wifiNetwork = wifiNet)
    }

    companion object {
        const val DRIVER_ID = "onvif_camera"
        const val SECRET_USERNAME = "cam_username"
        const val SECRET_PASSWORD = "cam_password"
        const val SECRET_RTSP_MAIN_URL = "cam_rtsp_main_url"
        const val SECRET_RTSP_SUB_URL = "cam_rtsp_sub_url"
        const val META_DISCOVERY_TYPE = "discovery_type"
        const val META_RTSP_PORT = "rtsp_port"
        const val META_XADDR = "xaddr"
        const val KEY_SELECTED_MAIN_URL = "selected_main_url"
        const val KEY_SELECTED_SUB_URL = "selected_sub_url"
    }
}
