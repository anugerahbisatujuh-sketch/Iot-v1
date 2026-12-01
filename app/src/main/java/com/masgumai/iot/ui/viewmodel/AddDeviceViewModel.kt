package com.masgumai.iot.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masgumai.iot.core.driver.DeviceDriver
import com.masgumai.iot.core.driver.DiscoveredDevice
import com.masgumai.iot.core.driver.DriverRegistry
import com.masgumai.iot.core.driver.PairingInput
import com.masgumai.iot.core.driver.UnsupportedDiscoveredDevice
import com.masgumai.iot.data.repository.SmartHomeRepository
import com.masgumai.iot.drivers.gree.GreeDriver
import com.masgumai.iot.drivers.gree.GreeUndecryptableHit
import com.masgumai.iot.drivers.onvif.OnvifCameraDriver
import com.masgumai.iot.drivers.onvif.RtspCandidateSelectionRequiredException
import com.masgumai.iot.drivers.onvif.RtspStreamCandidate
import com.masgumai.iot.transport.UnsupportedTvDiscoveryService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

data class AddDeviceUiState(
    val isScanning: Boolean = false,
    val discoveredDevices: List<DiscoveredDevice> = emptyList(),
    val unsupportedTvs: List<UnsupportedDiscoveredDevice> = emptyList(),
    val greeUndecryptableHits: List<GreeUndecryptableHit> = emptyList(),
    val scanStatusText: String = "Memindai otomatis perangkat WiFi, Smart TV & CCTV di jaringan lokal...",
    val pairingTarget: DiscoveredDevice? = null,
    val isPairing: Boolean = false,
    val pairingError: String? = null,
    val rtspCandidates: List<RtspStreamCandidate> = emptyList(),
    val unavailableStubMessage: String? = null
)

@HiltViewModel
class AddDeviceViewModel @Inject constructor(
    private val driverRegistry: DriverRegistry,
    private val repository: SmartHomeRepository,
    private val greeDriver: GreeDriver,
    private val unsupportedTvDiscoveryService: UnsupportedTvDiscoveryService
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddDeviceUiState())
    val uiState: StateFlow<AddDeviceUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null

    init {
        viewModelScope.launch {
            greeDriver.undecryptableHits.collect { hits ->
                _uiState.update { it.copy(greeUndecryptableHits = hits) }
            }
        }
    }

    fun allDrivers(): List<DeviceDriver> = driverRegistry.allDrivers()

    fun implementedDrivers(): List<DeviceDriver> = driverRegistry.implementedDrivers()

    fun getDriver(driverId: String): DeviceDriver? = driverRegistry.getDriver(driverId)

    fun startParallelScan() {
        scanJob?.cancel()
        greeDriver.clearUndecryptableHits()
        scanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    discoveredDevices = emptyList(),
                    unsupportedTvs = emptyList(),
                    greeUndecryptableHits = emptyList(),
                    scanStatusText = "Memindai AC, TV LG & CCTV lokal secara paralel (UDP, SSDP, WS-Discovery, mDNS, port RTSP)..."
                )
            }

            val found = mutableListOf<DiscoveredDevice>()
            val unsupported = mutableListOf<UnsupportedDiscoveredDevice>()

            withTimeoutOrNull(13_000L) {
                coroutineScope {
                    val supportedJob = launch {
                        runCatching {
                            driverRegistry.discoverAll().collect { device ->
                                val changed = synchronized(found) {
                                    val existingIdx = found.indexOfFirst {
                                        it.driverId == device.driverId && it.address == device.address
                                    }
                                    if (existingIdx < 0) {
                                        found.add(device)
                                        true
                                    } else {
                                        val existingType = found[existingIdx].rawMetadata[OnvifCameraDriver.META_DISCOVERY_TYPE]
                                        val incomingType = device.rawMetadata[OnvifCameraDriver.META_DISCOVERY_TYPE]
                                        if (existingType != "ONVIF" && incomingType == "ONVIF") {
                                            // Gabungkan / upgrade kandidat RTSP dengan metadata ONVIF yang lebih lengkap
                                            found[existingIdx] = device
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                }
                                if (changed) {
                                    // Hapus dari unsupported jika IP yang sama terdeteksi driver didukung (mis. LG)
                                    val updatedUnsupported = synchronized(unsupported) {
                                        unsupported.removeAll { it.address == device.address }
                                        unsupported.toList()
                                    }
                                    val snapshot = synchronized(found) { found.toList() }
                                    _uiState.update { state ->
                                        state.copy(
                                            discoveredDevices = snapshot,
                                            unsupportedTvs = updatedUnsupported,
                                            scanStatusText = "Ditemukan ${snapshot.size} perangkat siap pairing..."
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val unsupportedJob = launch {
                        runCatching {
                            unsupportedTvDiscoveryService.discoverUnsupportedTvs(7500L).collect { tv ->
                                val alreadySupportedIp = synchronized(found) {
                                    found.any { it.address == tv.address }
                                }
                                if (!alreadySupportedIp) {
                                    val isNew = synchronized(unsupported) {
                                        if (unsupported.none { it.address == tv.address && it.brand == tv.brand }) {
                                            unsupported.add(tv)
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    if (isNew) {
                                        val snapshot = synchronized(unsupported) { unsupported.toList() }
                                        _uiState.update { state ->
                                            state.copy(unsupportedTvs = snapshot)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    supportedJob.join()
                    unsupportedJob.join()
                }
            }

            _uiState.update { state ->
                val summary = when {
                    found.isNotEmpty() ->
                        "Pemindaian selesai. ${found.size} perangkat siap dipairing."
                    unsupported.isNotEmpty() ->
                        "Ditemukan ${unsupported.size} TV lain (belum didukung). Periksa TV LG atau gunakan IP manual."
                    else ->
                        "Pemindaian selesai. Tidak ada perangkat ditemukan otomatis — tarik ke bawah untuk pindai ulang atau tambah IP manual."
                }
                state.copy(isScanning = false, scanStatusText = summary)
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        _uiState.update {
            it.copy(
                isScanning = false,
                scanStatusText = if (it.discoveredDevices.isNotEmpty()) {
                    "Pemindaian dihentikan. ${it.discoveredDevices.size} perangkat ditemukan."
                } else {
                    "Pemindaian dihentikan. Tekan Pindai Ulang atau tambah IP manual."
                }
            )
        }
    }

    fun openPairingDialog(device: DiscoveredDevice) {
        val driver = driverRegistry.getDriver(device.driverId)
        if (driver == null || !driver.isImplemented) {
            _uiState.update {
                it.copy(unavailableStubMessage = "Belum tersedia: ${driver?.displayName ?: device.driverId} masih berupa kerangka driver.")
            }
            return
        }
        _uiState.update {
            it.copy(
                pairingTarget = device,
                pairingError = null,
                rtspCandidates = emptyList()
            )
        }
    }

    fun openManualPairing(driver: DeviceDriver, ipAddress: String, extraValues: Map<String, String>) {
        if (!driver.isImplemented) {
            _uiState.update {
                it.copy(unavailableStubMessage = "Belum tersedia: ${driver.displayName} masih dalam tahap pengembangan (Segera hadir).")
            }
            return
        }
        val cleanIp = ipAddress.trim()
        if (cleanIp.isBlank()) {
            _uiState.update { it.copy(pairingError = "Alamat IP lokal wajib diisi.") }
            return
        }

        val manualCandidate = DiscoveredDevice(
            tempId = "manual_${driver.id}_$cleanIp",
            name = "${driver.displayName} ($cleanIp)",
            type = driver.supportedTypes.first(),
            driverId = driver.id,
            address = cleanIp,
            macAddress = extraValues["mac"]?.trim()?.takeIf { it.isNotBlank() },
            modelInfo = "Input IP Manual",
            requiresPairingInput = driver.manualConnectFields()
        )
        _uiState.update {
            it.copy(
                pairingTarget = manualCandidate,
                pairingError = null,
                rtspCandidates = emptyList()
            )
        }
    }

    fun dismissPairingDialog() {
        _uiState.update {
            it.copy(
                pairingTarget = null,
                pairingError = null,
                isPairing = false,
                rtspCandidates = emptyList()
            )
        }
    }

    fun onDriverCatalogClick(driver: DeviceDriver, onImplementedSelected: (DeviceDriver) -> Unit) {
        if (!driver.isImplemented) {
            _uiState.update {
                it.copy(
                    unavailableStubMessage = "Belum tersedia. Driver \"${driver.displayName}\" belum diimplementasikan penuh (Segera hadir)."
                )
            }
        } else {
            onImplementedSelected(driver)
        }
    }

    fun dismissUnavailableDialog() {
        _uiState.update { it.copy(unavailableStubMessage = null) }
    }

    fun clearRtspCandidates() {
        _uiState.update { it.copy(rtspCandidates = emptyList(), pairingError = null) }
    }

    fun selectRtspCandidate(
        candidate: RtspStreamCandidate,
        baseInput: PairingInput,
        onSuccess: (String) -> Unit
    ) {
        val mergedValues = baseInput.values.toMutableMap().apply {
            put(OnvifCameraDriver.KEY_SELECTED_MAIN_URL, candidate.mainUrl)
            put(OnvifCameraDriver.KEY_SELECTED_SUB_URL, candidate.subUrl ?: candidate.mainUrl)
        }
        _uiState.update { it.copy(rtspCandidates = emptyList()) }
        pairTarget(baseInput.copy(values = mergedValues), onSuccess)
    }

    fun pairTarget(
        input: PairingInput,
        onSuccess: (String) -> Unit
    ) {
        val target = _uiState.value.pairingTarget ?: return
        val driver = driverRegistry.getDriver(target.driverId)
        if (driver == null || !driver.isImplemented) {
            _uiState.update { it.copy(pairingError = "Belum tersedia.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isPairing = true, pairingError = null) }
            val result = driver.pair(target, input)
            result.onSuccess { pairedDevice ->
                repository.saveDevice(pairedDevice)
                _uiState.update {
                    it.copy(
                        isPairing = false,
                        pairingTarget = null,
                        pairingError = null,
                        rtspCandidates = emptyList()
                    )
                }
                onSuccess("Berhasil menambahkan \"${pairedDevice.name}\".")
            }.onFailure { err ->
                if (err is RtspCandidateSelectionRequiredException) {
                    _uiState.update {
                        it.copy(
                            isPairing = false,
                            pairingError = null,
                            rtspCandidates = err.candidates
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isPairing = false,
                            pairingError = err.localizedMessage ?: "Gagal pairing dengan perangkat."
                        )
                    }
                }
            }
        }
    }
}
