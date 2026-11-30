package com.masgumai.iot.ui.viewmodel

import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masgumai.iot.core.driver.DriverRegistry
import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.CommandHistoryEntry
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceState
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.core.model.Room
import com.masgumai.iot.core.model.Scene
import com.masgumai.iot.core.system.DeviceCapabilitiesInspector
import com.masgumai.iot.core.system.PhoneCapabilitiesSnapshot
import com.masgumai.iot.data.preferences.ThemeMode
import com.masgumai.iot.data.preferences.UserPreferences
import com.masgumai.iot.data.preferences.UserPreferencesRepository
import com.masgumai.iot.data.repository.SmartHomeRepository
import com.masgumai.iot.security.BiometricAuthManager
import com.masgumai.iot.security.CredentialStore
import com.masgumai.iot.voice.SpeechRecognitionManager
import com.masgumai.iot.voice.SpeechUiState
import com.masgumai.iot.voice.VoiceCommandParser
import com.masgumai.iot.voice.VoiceParseResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class PendingSecurityAction {
    data class DeviceCommand(
        val device: Device,
        val command: Command,
        val sourceLabel: String,
        val isDemo: Boolean = false
    ) : PendingSecurityAction()

    data class SceneExecution(
        val scene: Scene
    ) : PendingSecurityAction()
}

data class VoiceStepOutcome(
    val deviceName: String?,
    val commandText: String,
    val statusText: String,
    val isSuccess: Boolean
)

data class VoiceSheetUiState(
    val isVisible: Boolean = false,
    val showFirstTimeHint: Boolean = true,
    val recognizedTranscript: String? = null,
    val stepOutcomes: List<VoiceStepOutcome> = emptyList()
)

data class HomeUiState(
    val devices: List<Device> = emptyList(),
    val demoDevices: List<Device> = emptyList(),
    val rooms: List<Room> = emptyList(),
    val scenes: List<Scene> = emptyList(),
    val selectedRoomId: String? = null,
    val busyDeviceIds: Set<String> = emptySet(),
    val preferences: UserPreferences = UserPreferences(),
    val speechState: SpeechUiState = SpeechUiState.Idle,
    val voiceSheet: VoiceSheetUiState = VoiceSheetUiState(),
    val preferencesLoaded: Boolean = false
) {
    val activeDevices: List<Device>
        get() = if (preferences.isDemoMode) demoDevices else devices

    val filteredDevices: List<Device>
        get() = if (selectedRoomId == null) {
            activeDevices
        } else {
            activeDevices.filter { it.roomId == selectedRoomId }
        }
}

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repository: SmartHomeRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val driverRegistry: DriverRegistry,
    private val capabilitiesInspector: DeviceCapabilitiesInspector,
    private val biometricAuthManager: BiometricAuthManager,
    private val credentialStore: CredentialStore,
    private val speechRecognitionManager: SpeechRecognitionManager,
    private val voiceCommandParser: VoiceCommandParser
) : ViewModel() {

    private val selectedRoomId = MutableStateFlow<String?>(null)
    private val busyDeviceIds = MutableStateFlow<Set<String>>(emptySet())
    private val demoDevicesState = MutableStateFlow(createDemoSampleDevices())
    private val voiceSheetState = MutableStateFlow(VoiceSheetUiState())
    private val preferencesLoadedState = MutableStateFlow(false)

    private val _pendingSecurityAction = MutableStateFlow<PendingSecurityAction?>(null)
    val pendingSecurityAction: StateFlow<PendingSecurityAction?> = _pendingSecurityAction.asStateFlow()

    private val _capabilitiesSnapshot = MutableStateFlow(capabilitiesInspector.inspect())
    val capabilitiesSnapshot: StateFlow<PhoneCapabilitiesSnapshot> = _capabilitiesSnapshot.asStateFlow()

    val commandHistory: StateFlow<List<CommandHistoryEntry>> = repository.commandHistory
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val observerJobs = mutableMapOf<String, Job>()

    val uiState: StateFlow<HomeUiState> = combine(
        repository.devices,
        demoDevicesState,
        repository.rooms,
        repository.scenes,
        selectedRoomId,
        busyDeviceIds,
        preferencesRepository.preferences,
        speechRecognitionManager.state,
        voiceSheetState
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val devices = values[0] as List<Device>
        @Suppress("UNCHECKED_CAST")
        val demoDevices = values[1] as List<Device>
        @Suppress("UNCHECKED_CAST")
        val rooms = values[2] as List<Room>
        @Suppress("UNCHECKED_CAST")
        val scenes = values[3] as List<Scene>
        val roomFilter = values[4] as String?
        @Suppress("UNCHECKED_CAST")
        val busy = values[5] as Set<String>
        val prefs = values[6] as UserPreferences
        val speech = values[7] as SpeechUiState
        val sheet = values[8] as VoiceSheetUiState

        HomeUiState(
            devices = devices,
            demoDevices = demoDevices,
            rooms = rooms,
            scenes = scenes,
            selectedRoomId = roomFilter,
            busyDeviceIds = busy,
            preferences = prefs,
            speechState = speech,
            voiceSheet = sheet,
            preferencesLoaded = preferencesLoadedState.value
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect {
                preferencesLoadedState.value = true
            }
        }
        viewModelScope.launch {
            repository.ensureDefaultRoomsIfEmpty()
        }
        viewModelScope.launch {
            repository.devices.collect { deviceList ->
                syncStateObservers(deviceList)
            }
        }
    }

    private fun syncStateObservers(devices: List<Device>) {
        val activeIds = devices.map { it.id }.toSet()
        observerJobs.keys.filter { it !in activeIds }.forEach { removedId ->
            observerJobs.remove(removedId)?.cancel()
        }

        devices.forEach { device ->
            val driver = driverRegistry.getDriver(device.driverId)
            if (driver != null && driver.isImplemented && !observerJobs.containsKey(device.id)) {
                observerJobs[device.id] = viewModelScope.launch {
                    driver.observeState(device).collect { newState ->
                        repository.updateDeviceState(device.id, newState)
                    }
                }
            }
        }
    }

    fun refreshCapabilities() {
        _capabilitiesSnapshot.value = capabilitiesInspector.inspect()
    }

    fun markOnboardingCompleted() {
        viewModelScope.launch {
            preferencesRepository.markOnboardingCompleted()
        }
    }

    fun markCapabilitiesChecked() {
        viewModelScope.launch {
            preferencesRepository.markCapabilitiesChecked()
        }
    }

    fun selectRoomFilter(roomId: String?) {
        selectedRoomId.value = roomId
    }

    fun sendCommand(device: Device, command: Command, sourceLabel: String = "Layar") {
        val isDemo = device.metadata["demo"] == "true"
        if (isDemo) {
            if (requiresSecurityConfirmationForDevice(device, command)) {
                _pendingSecurityAction.value = PendingSecurityAction.DeviceCommand(
                    device = device,
                    command = command,
                    sourceLabel = sourceLabel,
                    isDemo = true
                )
                return
            }
            applyDemoCommand(device, command)
            return
        }

        val driver = driverRegistry.getDriver(device.driverId)
        if (driver == null || !driver.isImplemented) {
            _snackbarMessages.tryEmit("Belum tersedia: driver ${device.driverId} masih dalam pengembangan.")
            return
        }

        if (repository.requiresSecurityConfirmation(device, command)) {
            _pendingSecurityAction.value = PendingSecurityAction.DeviceCommand(
                device = device,
                command = command,
                sourceLabel = sourceLabel,
                isDemo = false
            )
            return
        }

        executeDeviceCommandInternal(device, command, sourceLabel)
    }

    private fun requiresSecurityConfirmationForDevice(device: Device, command: Command): Boolean {
        val driver = driverRegistry.getDriver(device.driverId)
        if (driver != null) return driver.requiresSecurityConfirmation(command)
        return (command is Command.SetOpenClose && command.open) ||
            (command is Command.SetLock && !command.locked)
    }

    private fun applyDemoCommand(device: Device, command: Command) {
        demoDevicesState.update { list ->
            list.map { item ->
                if (item.id == device.id) {
                    item.copy(state = item.state.applyOptimistic(command))
                } else {
                    item
                }
            }
        }
    }

    private fun executeDeviceCommandInternal(device: Device, command: Command, sourceLabel: String) {
        viewModelScope.launch {
            busyDeviceIds.value = busyDeviceIds.value + device.id
            val result = repository.executeCommand(device, command, source = sourceLabel)
            busyDeviceIds.value = busyDeviceIds.value - device.id

            result.onFailure { err ->
                _snackbarMessages.tryEmit("${device.name}: ${err.localizedMessage ?: "Gagal mengirim perintah"}")
            }
        }
    }

    fun triggerScene(scene: Scene) {
        viewModelScope.launch {
            if (scene.actions.isEmpty()) {
                _snackbarMessages.tryEmit("Scene \"${scene.name}\" belum memiliki aksi perangkat.")
                return@launch
            }
            if (repository.sceneRequiresSecurityConfirmation(scene)) {
                _pendingSecurityAction.value = PendingSecurityAction.SceneExecution(scene)
                return@launch
            }
            executeSceneInternal(scene)
        }
    }

    private fun executeSceneInternal(scene: Scene) {
        viewModelScope.launch {
            val result = repository.executeScene(scene)
            result.onSuccess {
                _snackbarMessages.tryEmit("Scene \"${scene.name}\" berhasil dijalankan.")
            }.onFailure { err ->
                _snackbarMessages.tryEmit("Sebagian aksi gagal: ${err.localizedMessage}")
            }
        }
    }

    fun dismissPendingSecurityAction() {
        _pendingSecurityAction.value = null
    }

    fun confirmAndVerifySecurityAction(activity: FragmentActivity) {
        val pending = _pendingSecurityAction.value ?: return
        viewModelScope.launch {
            val title = "Konfirmasi Keamanan"
            val subtitle = when (pending) {
                is PendingSecurityAction.DeviceCommand ->
                    "${pending.command.describeId()} pada ${pending.device.name}"
                is PendingSecurityAction.SceneExecution ->
                    "Jalankan skenario sensitif \"${pending.scene.name}\""
            }

            val authResult = biometricAuthManager.authenticate(activity, title, subtitle)
            _pendingSecurityAction.value = null

            authResult.onSuccess {
                when (pending) {
                    is PendingSecurityAction.DeviceCommand -> {
                        if (pending.isDemo) {
                            applyDemoCommand(pending.device, pending.command)
                        } else {
                            executeDeviceCommandInternal(pending.device, pending.command, pending.sourceLabel)
                        }
                    }
                    is PendingSecurityAction.SceneExecution ->
                        executeSceneInternal(pending.scene)
                }
            }.onFailure { err ->
                _snackbarMessages.tryEmit("Verifikasi keamanan dibatalkan: ${err.localizedMessage ?: "Tidak terverifikasi"}")
            }
        }
    }

    fun openVoiceSheetAndListen(canListen: Boolean) {
        voiceSheetState.update {
            it.copy(
                isVisible = true,
                recognizedTranscript = null,
                stepOutcomes = emptyList()
            )
        }
        if (canListen) {
            startVoiceListening()
        }
    }

    fun closeVoiceSheet() {
        speechRecognitionManager.stopListening()
        speechRecognitionManager.resetState()
        voiceSheetState.update {
            it.copy(
                isVisible = false,
                showFirstTimeHint = false
            )
        }
    }

    fun startVoiceListening() {
        voiceSheetState.update {
            it.copy(
                isVisible = true,
                recognizedTranscript = null,
                stepOutcomes = emptyList()
            )
        }
        speechRecognitionManager.startListening { transcript ->
            processVoiceTranscript(transcript)
        }
    }

    fun stopVoiceListening() {
        speechRecognitionManager.stopListening()
    }

    fun processVoiceTranscript(transcript: String) {
        val current = uiState.value
        val activeDevices = current.activeDevices
        val parsedList = voiceCommandParser.parseCompound(transcript, activeDevices, current.rooms)

        val outcomes = mutableListOf<VoiceStepOutcome>()
        parsedList.forEach { parsed ->
            when (parsed) {
                is VoiceParseResult.Matched -> {
                    val isDemo = parsed.device.metadata["demo"] == "true"
                    val needsBio = requiresSecurityConfirmationForDevice(parsed.device, parsed.command)
                    val statusMsg = when {
                        needsBio -> "Menunggu verifikasi biometrik/PIN"
                        isDemo -> "Diterapkan (Mode Demo)"
                        else -> "Perintah dikirim"
                    }
                    outcomes += VoiceStepOutcome(
                        deviceName = parsed.device.name,
                        commandText = parsed.command.describeId(),
                        statusText = statusMsg,
                        isSuccess = true
                    )
                    sendCommand(parsed.device, parsed.command, sourceLabel = "Suara")
                }
                is VoiceParseResult.Ambiguous -> {
                    val names = parsed.candidates.joinToString(", ") { it.name }
                    outcomes += VoiceStepOutcome(
                        deviceName = null,
                        commandText = parsed.rawText,
                        statusText = "Ambigu ($names) — sebutkan lebih spesifik",
                        isSuccess = false
                    )
                }
                is VoiceParseResult.NoMatch -> {
                    outcomes += VoiceStepOutcome(
                        deviceName = null,
                        commandText = parsed.rawText,
                        statusText = parsed.reason,
                        isSuccess = false
                    )
                }
            }
        }

        voiceSheetState.update {
            it.copy(
                isVisible = true,
                showFirstTimeHint = false,
                recognizedTranscript = transcript,
                stepOutcomes = outcomes
            )
        }
    }

    fun saveRoom(name: String, iconName: String, existingId: String? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.saveRoom(name, iconName, existingId)
            _snackbarMessages.tryEmit("Ruangan \"$name\" disimpan.")
        }
    }

    fun deleteRoom(roomId: String) {
        viewModelScope.launch {
            if (selectedRoomId.value == roomId) {
                selectedRoomId.value = null
            }
            repository.deleteRoom(roomId)
            _snackbarMessages.tryEmit("Ruangan dihapus.")
        }
    }

    fun saveScene(scene: Scene) {
        viewModelScope.launch {
            repository.saveScene(scene)
            _snackbarMessages.tryEmit("Skenario \"${scene.name}\" disimpan.")
        }
    }

    fun deleteScene(sceneId: String) {
        viewModelScope.launch {
            repository.deleteScene(sceneId)
            _snackbarMessages.tryEmit("Skenario dihapus.")
        }
    }

    fun updateDeviceDetails(
        device: Device,
        newName: String,
        newRoomId: String?,
        aliasesCsv: String,
        macAddress: String?
    ) {
        if (device.metadata["demo"] == "true") {
            _snackbarMessages.tryEmit("Perangkat contoh Mode Demo tidak dapat diubah permanen.")
            return
        }
        viewModelScope.launch {
            val aliases = aliasesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
            repository.updateDeviceDetails(device, newName, newRoomId, aliases, macAddress)
            _snackbarMessages.tryEmit("Perangkat \"${newName.ifBlank { device.name }}\" diperbarui.")
        }
    }

    fun deleteDevice(device: Device) {
        if (device.metadata["demo"] == "true") {
            _snackbarMessages.tryEmit("Matikan Mode Demo di Profil untuk menyembunyikan kartu contoh.")
            return
        }
        viewModelScope.launch {
            observerJobs.remove(device.id)?.cancel()
            repository.deleteDevice(device.id)
            _snackbarMessages.tryEmit("Perangkat \"${device.name}\" dihapus.")
        }
    }

    fun clearCommandHistory() {
        viewModelScope.launch {
            repository.clearCommandHistory()
            _snackbarMessages.tryEmit("Riwayat perintah telah dihapus.")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDynamicColor(enabled) }
    }

    fun setVoiceFeedback(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setVoiceFeedback(enabled) }
    }

    fun setLocalNickname(nickname: String) {
        viewModelScope.launch {
            preferencesRepository.setLocalNickname(nickname)
            _snackbarMessages.tryEmit("Nama panggilan diperbarui.")
        }
    }

    fun setDemoMode(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDemoMode(enabled)
            _snackbarMessages.tryEmit(
                if (enabled) "Mode Demo aktif — menampilkan 8 kartu contoh tanpa akses jaringan."
                else "Mode Demo dimatikan."
            )
        }
    }

    fun clearStoredCredentials() {
        credentialStore.clearAll()
        _snackbarMessages.tryEmit("Semua kredensial terenkripsi telah dihapus dari Keystore.")
    }

    fun storedCredentialCount(): Int = credentialStore.storedKeyCount()

    fun biometricAvailabilityLabel(): String = biometricAuthManager.checkAvailability().labelId

    fun isBiometricAvailable(): Boolean = biometricAuthManager.checkAvailability().isUsable

    fun notifyMessage(msg: String) {
        _snackbarMessages.tryEmit(msg)
    }

    override fun onCleared() {
        super.onCleared()
        observerJobs.values.forEach { it.cancel() }
        speechRecognitionManager.stopListening()
    }

    private fun createDemoSampleDevices(): List<Device> {
        val demoMeta = mapOf("demo" to "true")
        return listOf(
            Device(
                id = "demo_ac",
                name = "AC",
                type = DeviceType.AC,
                driverId = "gree_ac",
                roomId = "room_bedroom",
                address = "192.168.1.101",
                capabilities = listOf(
                    Capability.OnOff,
                    Capability.Temperature(16, 30, 1),
                    Capability.Mode(listOf("Auto", "Cool", "Dry", "Fan", "Heat")),
                    Capability.FanSpeed(listOf("Auto", "Low", "Medium", "High"))
                ),
                state = DeviceState(isOn = true, targetTemp = 23, currentTemp = 25f, mode = "Cool", fanSpeed = "Auto", isOnline = true),
                aliases = listOf("AC kamar", "pendingin"),
                metadata = demoMeta
            ),
            Device(
                id = "demo_tv",
                name = "TV",
                type = DeviceType.TV,
                driverId = "lg_webos",
                roomId = "room_living",
                address = "192.168.1.102",
                capabilities = listOf(
                    Capability.OnOff,
                    Capability.Volume,
                    Capability.InputSource(listOf("HDMI_1", "HDMI_2", "HDMI_3", "AV_1"))
                ),
                state = DeviceState(isOn = true, volume = 18, isMuted = false, inputSource = "HDMI_1", isOnline = true),
                aliases = listOf("TV ruang tamu", "televisi"),
                metadata = demoMeta
            ),
            Device(
                id = "demo_lamp",
                name = "Lampu",
                type = DeviceType.LIGHT,
                driverId = "generic_http",
                roomId = "room_living",
                address = "192.168.1.103",
                capabilities = listOf(Capability.OnOff, Capability.Dimmer(0, 100), Capability.ColorTemp(2700, 6500)),
                state = DeviceState(isOn = true, brightness = 85, colorTempKelvin = 4000, isOnline = true),
                aliases = listOf("lampu utama"),
                metadata = demoMeta
            ),
            Device(
                id = "demo_cctv",
                name = "CCTV",
                type = DeviceType.CAMERA,
                driverId = "onvif_camera",
                roomId = "room_living",
                address = "192.168.1.104",
                capabilities = listOf(Capability.VideoStream("rtsp://demo.local/stream1")),
                state = DeviceState(isOn = true, isStreaming = false, isOnline = true),
                aliases = listOf("kamera depan"),
                metadata = demoMeta
            ),
            Device(
                id = "demo_fan",
                name = "Kipas Angin",
                type = DeviceType.FAN,
                driverId = "generic_http",
                roomId = "room_bedroom",
                address = "192.168.1.105",
                capabilities = listOf(Capability.OnOff, Capability.FanSpeed(listOf("Low", "Medium", "High"))),
                state = DeviceState(isOn = true, fanSpeed = "Medium", isOnline = true),
                aliases = listOf("kipas"),
                metadata = demoMeta
            ),
            Device(
                id = "demo_gate",
                name = "Gerbang",
                type = DeviceType.GATE,
                driverId = "smart_gate",
                roomId = null,
                address = "192.168.1.106",
                capabilities = listOf(Capability.OpenClose, Capability.PositionPercent),
                state = DeviceState(isOn = false, isOpen = false, positionPercent = 0, isOnline = true),
                aliases = listOf("pagar depan"),
                metadata = demoMeta
            ),
            Device(
                id = "demo_door",
                name = "Pintu Rumah",
                type = DeviceType.DOOR_LOCK,
                driverId = "smart_lock",
                roomId = null,
                address = "192.168.1.107",
                capabilities = listOf(Capability.LockUnlock),
                state = DeviceState(isOn = true, isLocked = true, isOnline = true),
                aliases = listOf("pintu utama", "kunci pintu"),
                metadata = demoMeta
            ),
            Device(
                id = "demo_vacuum",
                name = "Robot Pembersih",
                type = DeviceType.VACUUM,
                driverId = "robot_vacuum",
                roomId = "room_living",
                address = "192.168.1.108",
                capabilities = listOf(Capability.OnOff, Capability.VacuumControl(true, true, true)),
                state = DeviceState(isOn = true, vacuumStatus = "Membersihkan", isOnline = true),
                aliases = listOf("vakum", "robot sapu"),
                metadata = demoMeta
            )
        )
    }
}
