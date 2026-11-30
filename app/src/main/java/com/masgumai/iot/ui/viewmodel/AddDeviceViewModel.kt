package com.masgumai.iot.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masgumai.iot.core.driver.DeviceDriver
import com.masgumai.iot.core.driver.DiscoveredDevice
import com.masgumai.iot.core.driver.DriverRegistry
import com.masgumai.iot.core.driver.PairingInput
import com.masgumai.iot.data.repository.SmartHomeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AddDeviceUiState(
    val isScanning: Boolean = false,
    val discoveredDevices: List<DiscoveredDevice> = emptyList(),
    val scanStatusText: String = "Tekan Pindai untuk mencari perangkat WiFi lokal melalui semua driver aktif.",
    val pairingTarget: DiscoveredDevice? = null,
    val isPairing: Boolean = false,
    val pairingError: String? = null,
    val unavailableStubMessage: String? = null
)

@HiltViewModel
class AddDeviceViewModel @Inject constructor(
    private val driverRegistry: DriverRegistry,
    private val repository: SmartHomeRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddDeviceUiState())
    val uiState: StateFlow<AddDeviceUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null

    fun allDrivers(): List<DeviceDriver> = driverRegistry.allDrivers()

    fun implementedDrivers(): List<DeviceDriver> = driverRegistry.implementedDrivers()

    fun getDriver(driverId: String): DeviceDriver? = driverRegistry.getDriver(driverId)

    fun startParallelScan() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    discoveredDevices = emptyList(),
                    scanStatusText = "Memindai jaringan WiFi lokal secara paralel (${implementedDrivers().size} driver aktif)..."
                )
            }

            val found = mutableListOf<DiscoveredDevice>()
            runCatching {
                driverRegistry.discoverAll().collect { device ->
                    if (found.none { it.tempId == device.tempId && it.address == device.address }) {
                        found.add(device)
                        _uiState.update { state ->
                            state.copy(
                                discoveredDevices = found.toList(),
                                scanStatusText = "Ditemukan ${found.size} perangkat di jaringan lokal."
                            )
                        }
                    }
                }
            }

            _uiState.update { state ->
                val summary = if (found.isEmpty()) {
                    "Pemindaian selesai. Tidak ada perangkat ditemukan otomatis — Anda dapat menambah IP manual."
                } else {
                    "Pemindaian selesai. ${found.size} perangkat siap dipairing."
                }
                state.copy(isScanning = false, scanStatusText = summary)
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        _uiState.update { it.copy(isScanning = false) }
    }

    fun openPairingDialog(device: DiscoveredDevice) {
        val driver = driverRegistry.getDriver(device.driverId)
        if (driver == null || !driver.isImplemented) {
            _uiState.update {
                it.copy(unavailableStubMessage = "Belum tersedia: ${driver?.displayName ?: device.driverId} masih berupa kerangka driver.")
            }
            return
        }
        _uiState.update { it.copy(pairingTarget = device, pairingError = null) }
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
        _uiState.update { it.copy(pairingTarget = manualCandidate, pairingError = null) }
    }

    fun dismissPairingDialog() {
        _uiState.update { it.copy(pairingTarget = null, pairingError = null, isPairing = false) }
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
                        pairingError = null
                    )
                }
                onSuccess("Berhasil menambahkan \"${pairedDevice.name}\".")
            }.onFailure { err ->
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
