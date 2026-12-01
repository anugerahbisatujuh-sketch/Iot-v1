package com.masgumai.iot.ui.viewmodel

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masgumai.iot.core.driver.DriverRegistry
import com.masgumai.iot.core.driver.RemoteSessionStatus
import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.CommandHistoryEntry
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceState
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.core.model.Room
import com.masgumai.iot.core.model.Scene
import com.masgumai.iot.core.model.TvApp
import com.masgumai.iot.core.system.DeviceCapabilitiesInspector
import com.masgumai.iot.core.system.HardwareVolumeDirection
import com.masgumai.iot.core.system.HardwareVolumeDispatcher
import com.masgumai.iot.core.system.PhoneCapabilitiesSnapshot
import com.masgumai.iot.data.preferences.ThemeMode
import com.masgumai.iot.data.preferences.UserPreferences
import com.masgumai.iot.data.preferences.UserPreferencesRepository
import com.masgumai.iot.data.preferences.VoiceControlMode
import com.masgumai.iot.data.repository.SmartHomeRepository
import com.masgumai.iot.drivers.gree.GreeDriver
import com.masgumai.iot.drivers.gree.GreeProtocolMode
import com.masgumai.iot.drivers.gree.GreeProtocolVersion
import com.masgumai.iot.security.BiometricAuthManager
import com.masgumai.iot.security.CredentialStore
import com.masgumai.iot.voice.SpeechRecognitionManager
import com.masgumai.iot.voice.SpeechRecognizerWakeEngine
import com.masgumai.iot.voice.SpeechUiState
import com.masgumai.iot.voice.VoiceAppIntentDispatcher
import com.masgumai.iot.voice.VoiceCommandParser
import com.masgumai.iot.voice.VoiceLaunchAction
import com.masgumai.iot.voice.VoiceNotificationHelper
import com.masgumai.iot.voice.VoiceParseResult
import com.masgumai.iot.voice.VoiceTtsFeedbackManager
import com.masgumai.iot.voice.VoiceWakeForegroundService
import com.masgumai.iot.voice.WakeEvent
import com.masgumai.iot.voice.WakeWordMatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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

    data class OpenCameraLiveView(
        val device: Device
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

data class OfflineVoiceMissingDialogState(
    val reason: String,
    val needsPackDownload: Boolean
)

data class WakeWordTestUiState(
    val isTesting: Boolean = false,
    val liveTranscript: String = "",
    val rmsDb: Float = 0f,
    val detectionCount: Int = 0,
    val lastMatchedAlias: String? = null,
    val statusMessage: String = "Siap menguji 'Halo MasGum' secara on-device."
)

data class WakeWordTrainUiState(
    val isVisible: Boolean = false,
    val totalSteps: Int = 5,
    val isCapturing: Boolean = false,
    val capturedSamples: List<String> = emptyList(),
    val statusMessage: String = "Ucapkan 'Halo MasGum' sebanyak 5 kali untuk melatih variasi pelafalan Anda."
)

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: SmartHomeRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val driverRegistry: DriverRegistry,
    private val capabilitiesInspector: DeviceCapabilitiesInspector,
    private val biometricAuthManager: BiometricAuthManager,
    private val credentialStore: CredentialStore,
    private val speechRecognitionManager: SpeechRecognitionManager,
    private val speechRecognizerWakeEngine: SpeechRecognizerWakeEngine,
    private val voiceCommandParser: VoiceCommandParser,
    private val voiceTtsFeedbackManager: VoiceTtsFeedbackManager,
    private val voiceNotificationHelper: VoiceNotificationHelper,
    private val voiceAppIntentDispatcher: VoiceAppIntentDispatcher,
    private val hardwareVolumeDispatcher: HardwareVolumeDispatcher
) : ViewModel() {

    private val selectedRoomId = MutableStateFlow<String?>(null)
    private val busyDeviceIds = MutableStateFlow<Set<String>>(emptySet())
    private val demoDevicesState = MutableStateFlow(createDemoSampleDevices())
    private val voiceSheetState = MutableStateFlow(VoiceSheetUiState())
    private val preferencesLoadedState = MutableStateFlow(false)

    private val _offlineVoiceMissingDialog = MutableStateFlow<OfflineVoiceMissingDialogState?>(null)
    val offlineVoiceMissingDialog: StateFlow<OfflineVoiceMissingDialogState?> = _offlineVoiceMissingDialog.asStateFlow()

    private val _wakeWordTestState = MutableStateFlow(WakeWordTestUiState())
    val wakeWordTestState: StateFlow<WakeWordTestUiState> = _wakeWordTestState.asStateFlow()

    private val _wakeWordTrainState = MutableStateFlow(WakeWordTrainUiState())
    val wakeWordTrainState: StateFlow<WakeWordTrainUiState> = _wakeWordTrainState.asStateFlow()

    val pendingVoiceLaunchAction: StateFlow<VoiceLaunchAction?> = voiceAppIntentDispatcher.pendingAction

    private val _pendingSecurityAction = MutableStateFlow<PendingSecurityAction?>(null)
    val pendingSecurityAction: StateFlow<PendingSecurityAction?> = _pendingSecurityAction.asStateFlow()

    private val _capabilitiesSnapshot = MutableStateFlow(capabilitiesInspector.inspect())
    val capabilitiesSnapshot: StateFlow<PhoneCapabilitiesSnapshot> = _capabilitiesSnapshot.asStateFlow()

    private val _remoteSessionStatus = MutableStateFlow<RemoteSessionStatus>(RemoteSessionStatus.Idle)
    val remoteSessionStatus: StateFlow<RemoteSessionStatus> = _remoteSessionStatus.asStateFlow()

    private val _remoteInstalledApps = MutableStateFlow<List<TvApp>>(emptyList())
    val remoteInstalledApps: StateFlow<List<TvApp>> = _remoteInstalledApps.asStateFlow()

    private val _isLoadingRemoteApps = MutableStateFlow(false)
    val isLoadingRemoteApps: StateFlow<Boolean> = _isLoadingRemoteApps.asStateFlow()

    private var activeRemoteDeviceId: String? = null
    private var remoteSessionJob: Job? = null
    private var wakeTestJob: Job? = null
    private var shouldRestore24hServiceAfterTestOrTrain = false

    val commandHistory: StateFlow<List<CommandHistoryEntry>> = repository.commandHistory
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _liveViewNavigationEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val liveViewNavigationEvents: SharedFlow<String> = _liveViewNavigationEvents.asSharedFlow()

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
            preferencesRepository.preferences.collect { prefs ->
                preferencesLoadedState.value = true
                hardwareVolumeDispatcher.isRemoteScreenInterceptActive =
                    activeRemoteDeviceId != null && prefs.useHardwareVolumeForTvRemote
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
        viewModelScope.launch {
            repository.ipRecoveredNotifications.collect { message ->
                _snackbarMessages.tryEmit(message)
            }
        }
        viewModelScope.launch {
            hardwareVolumeDispatcher.events.collect { direction ->
                val targetId = activeRemoteDeviceId ?: return@collect
                val device = uiState.value.activeDevices.firstOrNull { it.id == targetId } ?: return@collect
                val cmd = when (direction) {
                    HardwareVolumeDirection.UP -> Command.VolumeUp
                    HardwareVolumeDirection.DOWN -> Command.VolumeDown
                }
                sendCommand(device, cmd, sourceLabel = "Tombol Volume HP")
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
            val isLowLatencyRemoteCmd = command is Command.SendKey ||
                command is Command.PointerMove ||
                command is Command.PointerClick ||
                command is Command.PointerScroll ||
                command is Command.VolumeUp ||
                command is Command.VolumeDown ||
                command is Command.ChannelUp ||
                command is Command.ChannelDown ||
                command is Command.Media

            if (!isLowLatencyRemoteCmd) {
                busyDeviceIds.value = busyDeviceIds.value + device.id
            }
            val result = repository.executeCommand(device, command, source = sourceLabel)
            if (!isLowLatencyRemoteCmd) {
                busyDeviceIds.value = busyDeviceIds.value - device.id
            }

            result.onFailure { err ->
                _snackbarMessages.tryEmit("${device.name}: ${err.localizedMessage ?: "Gagal mengirim perintah"}")
            }
        }
    }

    fun openRemoteSession(device: Device) {
        activeRemoteDeviceId = device.id
        hardwareVolumeDispatcher.isRemoteScreenInterceptActive =
            uiState.value.preferences.useHardwareVolumeForTvRemote

        remoteSessionJob?.cancel()
        if (device.metadata["demo"] == "true") {
            _remoteSessionStatus.value = RemoteSessionStatus.Connected(
                hasPointerSocket = true,
                activeAddress = device.address
            )
            _remoteInstalledApps.value = DEMO_TV_APPS
            return
        }

        _remoteInstalledApps.value = emptyList()
        remoteSessionJob = viewModelScope.launch {
            repository.observeRemoteSession(device).collect { status ->
                _remoteSessionStatus.value = status
            }
        }
        viewModelScope.launch {
            repository.openRemoteSession(device)
        }
    }

    fun closeRemoteSession(device: Device) {
        if (activeRemoteDeviceId == device.id) {
            activeRemoteDeviceId = null
            hardwareVolumeDispatcher.isRemoteScreenInterceptActive = false
        }
        remoteSessionJob?.cancel()
        remoteSessionJob = null
        _remoteSessionStatus.value = RemoteSessionStatus.Idle
        if (device.metadata["demo"] != "true") {
            viewModelScope.launch {
                repository.closeRemoteSession(device)
            }
        }
    }

    fun loadInstalledApps(device: Device) {
        if (device.metadata["demo"] == "true") {
            _remoteInstalledApps.value = DEMO_TV_APPS
            return
        }
        viewModelScope.launch {
            _isLoadingRemoteApps.value = true
            repository.fetchInstalledApps(device)
                .onSuccess { apps ->
                    _remoteInstalledApps.value = apps
                }
                .onFailure { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Gagal memuat daftar aplikasi TV")
                }
            _isLoadingRemoteApps.value = false
        }
    }

    fun rePairRemoteTv(device: Device) {
        if (device.metadata["demo"] == "true") {
            _remoteSessionStatus.value = RemoteSessionStatus.Connected(
                hasPointerSocket = true,
                activeAddress = device.address
            )
            _snackbarMessages.tryEmit("TV demo siap digunakan.")
            return
        }
        viewModelScope.launch {
            repository.rePairRemote(device)
                .onSuccess {
                    _snackbarMessages.tryEmit("TV berhasil dipasangkan ulang.")
                }
                .onFailure { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Gagal memasangkan ulang TV.")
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

    fun openCameraLiveView(device: Device) {
        if (uiState.value.preferences.requireBiometricForCctv) {
            _pendingSecurityAction.value = PendingSecurityAction.OpenCameraLiveView(device)
        } else {
            _liveViewNavigationEvents.tryEmit(device.id)
        }
    }

    fun resolveCameraStreams(device: Device): Pair<String?, String?> {
        return repository.resolveCameraStreams(device)
    }

    fun dismissPendingSecurityAction() {
        _pendingSecurityAction.value = null
    }

    fun confirmAndVerifySecurityAction(activity: FragmentActivity) {
        val pending = _pendingSecurityAction.value ?: return
        viewModelScope.launch {
            val title = when (pending) {
                is PendingSecurityAction.OpenCameraLiveView -> "Akses Live View CCTV"
                else -> "Konfirmasi Keamanan"
            }
            val subtitle = when (pending) {
                is PendingSecurityAction.DeviceCommand ->
                    "${pending.command.describeId()} pada ${pending.device.name}"
                is PendingSecurityAction.SceneExecution ->
                    "Jalankan skenario sensitif \"${pending.scene.name}\""
                is PendingSecurityAction.OpenCameraLiveView ->
                    "Verifikasi untuk membuka kamera \"${pending.device.name}\""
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
                    is PendingSecurityAction.OpenCameraLiveView ->
                        _liveViewNavigationEvents.tryEmit(pending.device.id)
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

    fun updateGreeProtocolMode(device: Device, mode: GreeProtocolMode) {
        if (device.metadata["demo"] == "true") {
            _snackbarMessages.tryEmit("Mode protokol demo diubah ke ${mode.labelId}.")
            return
        }
        viewModelScope.launch {
            repository.updateDeviceMetadata(device.id) { current ->
                buildMap {
                    putAll(current)
                    put(GreeDriver.META_PROTOCOL_MODE, mode.id)
                    when (mode) {
                        GreeProtocolMode.V1 -> put(GreeDriver.META_PROTOCOL, GreeProtocolVersion.V1.id)
                        GreeProtocolMode.V2 -> put(GreeDriver.META_PROTOCOL, GreeProtocolVersion.V2.id)
                        GreeProtocolMode.AUTO -> Unit
                    }
                }
            }
            _snackbarMessages.tryEmit("Mode protokol AC Gree diatur ke ${mode.labelId}.")
            val updatedDevice = repository.devices.first().firstOrNull { it.id == device.id }
            if (updatedDevice != null) {
                repository.executeCommand(updatedDevice, Command.RefreshState, source = "Protokol")
            }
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

    fun setUseHardwareVolumeForTvRemote(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setUseHardwareVolumeForTvRemote(enabled) }
    }

    fun setRequireBiometricForCctv(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setRequireBiometricForCctv(enabled) }
    }

    fun setBlockCctvScreenshots(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBlockCctvScreenshots(enabled) }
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

    fun setVoiceControlModePreferenceOnly(mode: VoiceControlMode) {
        viewModelScope.launch {
            preferencesRepository.setVoiceControlMode(mode)
        }
    }

    fun activate24hVoiceMode() {
        viewModelScope.launch {
            val hasMic = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) {
                _snackbarMessages.tryEmit("Izin mikrofon diperlukan untuk mengaktifkan Mode Suara 24 Jam.")
                return@launch
            }

            val support = speechRecognizerWakeEngine.checkOnDeviceIndonesianSupport()
            if (!support.supported) {
                preferencesRepository.setVoiceControlMode(VoiceControlMode.MANUAL)
                _offlineVoiceMissingDialog.value = OfflineVoiceMissingDialogState(
                    reason = support.reason,
                    needsPackDownload = support.needsIndonesianPackDownload
                )
                return@launch
            }

            preferencesRepository.setVoiceControlMode(VoiceControlMode.ALWAYS_ON_24H)
            preferencesRepository.setVoicePausedUntilMillis(0L)
            start24hVoiceForegroundService()
            _snackbarMessages.tryEmit("Mode Suara 24 Jam aktif. Katakan 'Halo MasGum'.")
        }
    }

    fun switchToManualVoiceMode() {
        viewModelScope.launch {
            stopWakeWordTest()
            preferencesRepository.setVoiceControlMode(VoiceControlMode.MANUAL)
            preferencesRepository.updateVoiceServiceStatus(
                isRunning = false,
                stateLabel = "Berhenti",
                lastReason = "Berpindah ke Mode Manual"
            )
            stop24hVoiceForegroundService()
            voiceNotificationHelper.cancelOngoingAndPrompts()
            _snackbarMessages.tryEmit("Beralih ke Mode Manual.")
        }
    }

    fun dismissOfflineVoiceMissingDialog() {
        _offlineVoiceMissingDialog.value = null
    }

    fun pauseVoice24h(minutes: Int) {
        viewModelScope.launch {
            val until = System.currentTimeMillis() + minutes * 60_000L
            preferencesRepository.setVoicePausedUntilMillis(until)
            _snackbarMessages.tryEmit("Mode Suara 24 Jam dijeda selama $minutes menit.")
        }
    }

    fun resumeVoice24h() {
        viewModelScope.launch {
            preferencesRepository.setVoicePausedUntilMillis(0L)
            if (uiState.value.preferences.voiceControlMode == VoiceControlMode.ALWAYS_ON_24H) {
                start24hVoiceForegroundService()
            }
            _snackbarMessages.tryEmit("Mode Suara 24 Jam dilanjutkan.")
        }
    }

    fun addWakeWordAlias(alias: String) {
        val norm = WakeWordMatcher.normalize(alias)
        if (norm.length < 4) {
            _snackbarMessages.tryEmit("Kata pemicu minimal 4 huruf agar tidak mudah salah pemicu.")
            return
        }
        viewModelScope.launch {
            preferencesRepository.addWakeWordAlias(norm)
            _snackbarMessages.tryEmit("Alias \"$norm\" ditambahkan.")
        }
    }

    fun removeWakeWordAlias(alias: String) {
        viewModelScope.launch {
            val current = uiState.value.preferences.wakeWordAliases
            val remaining = current.filterNot { WakeWordMatcher.normalize(it) == WakeWordMatcher.normalize(alias) }
            if (remaining.isEmpty()) {
                _snackbarMessages.tryEmit("Minimal harus tersisa satu kata pemicu aktif.")
                return@launch
            }
            preferencesRepository.setWakeWordAliases(remaining)
        }
    }

    fun resetWakeWordAliases() {
        viewModelScope.launch {
            preferencesRepository.setWakeWordAliases(WakeWordMatcher.DEFAULT_ALIASES)
            _snackbarMessages.tryEmit("Daftar kata pemicu dikembalikan ke bawaan.")
        }
    }

    fun setVoiceBeepEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setVoiceBeepEnabled(enabled) }
    }

    fun setVoiceVibrateEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setVoiceVibrateEnabled(enabled) }
    }

    fun setVoiceTtsResponseEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setVoiceTtsResponseEnabled(enabled) }
    }

    fun setVoiceOnlyOnWifi(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setVoiceOnlyOnWifi(enabled) }
    }

    fun setVoiceOnlyWhileCharging(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setVoiceOnlyWhileCharging(enabled) }
    }

    fun setVoiceSchedule(enabled: Boolean, startMinutes: Int, endMinutes: Int) {
        viewModelScope.launch {
            preferencesRepository.setVoiceSchedule(enabled, startMinutes, endMinutes)
        }
    }

    fun toggleWakeWordTest() {
        if (_wakeWordTestState.value.isTesting) {
            stopWakeWordTest()
            return
        }

        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _snackbarMessages.tryEmit("Izinkan mikrofon terlebih dahulu untuk menguji kata pemicu.")
            return
        }

        viewModelScope.launch {
            val support = speechRecognizerWakeEngine.checkOnDeviceIndonesianSupport()
            if (!support.supported) {
                _offlineVoiceMissingDialog.value = OfflineVoiceMissingDialogState(
                    reason = support.reason,
                    needsPackDownload = support.needsIndonesianPackDownload
                )
                return@launch
            }

            if (uiState.value.preferences.voiceControlMode == VoiceControlMode.ALWAYS_ON_24H) {
                shouldRestore24hServiceAfterTestOrTrain = true
                stop24hVoiceForegroundService()
                delay(250L)
            }

            val aliases = uiState.value.preferences.wakeWordAliases
            _wakeWordTestState.value = WakeWordTestUiState(
                isTesting = true,
                statusMessage = "Mendengarkan on-device... Ucapkan 'Halo MasGum'"
            )

            wakeTestJob?.cancel()
            wakeTestJob = viewModelScope.launch {
                speechRecognizerWakeEngine.events.collect { event ->
                    when (event) {
                        is WakeEvent.RmsChanged -> {
                            _wakeWordTestState.update { it.copy(rmsDb = event.rmsDb) }
                        }
                        is WakeEvent.TranscriptUpdate -> {
                            _wakeWordTestState.update { it.copy(liveTranscript = event.text) }
                        }
                        is WakeEvent.Detected -> {
                            voiceTtsFeedbackManager.playWakeFeedback(
                                beep = uiState.value.preferences.voiceBeepEnabled,
                                vibrate = uiState.value.preferences.voiceVibrateEnabled
                            )
                            _wakeWordTestState.update {
                                it.copy(
                                    detectionCount = it.detectionCount + 1,
                                    lastMatchedAlias = event.matchedAlias,
                                    liveTranscript = event.fullTranscript,
                                    statusMessage = "Terdeteksi! (${event.matchedAlias})"
                                )
                            }
                            delay(800L)
                            if (_wakeWordTestState.value.isTesting) {
                                speechRecognizerWakeEngine.start(uiState.value.preferences.wakeWordAliases)
                            }
                        }
                        is WakeEvent.AvailabilityError -> {
                            _wakeWordTestState.update {
                                it.copy(isTesting = false, statusMessage = event.reason)
                            }
                        }
                        else -> Unit
                    }
                }
            }
            speechRecognizerWakeEngine.start(aliases)
        }
    }

    fun stopWakeWordTest() {
        wakeTestJob?.cancel()
        wakeTestJob = null
        if (_wakeWordTestState.value.isTesting) {
            speechRecognizerWakeEngine.stop()
            _wakeWordTestState.update {
                it.copy(
                    isTesting = false,
                    rmsDb = 0f,
                    statusMessage = "Uji kata pemicu dihentikan."
                )
            }
            restore24hServiceIfNeeded()
        }
    }

    fun openWakeWordTraining() {
        stopWakeWordTest()
        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _snackbarMessages.tryEmit("Izinkan mikrofon untuk melatih kata pemicu.")
            return
        }
        viewModelScope.launch {
            val support = speechRecognizerWakeEngine.checkOnDeviceIndonesianSupport()
            if (!support.supported) {
                _offlineVoiceMissingDialog.value = OfflineVoiceMissingDialogState(
                    reason = support.reason,
                    needsPackDownload = support.needsIndonesianPackDownload
                )
                return@launch
            }
            if (uiState.value.preferences.voiceControlMode == VoiceControlMode.ALWAYS_ON_24H) {
                shouldRestore24hServiceAfterTestOrTrain = true
                stop24hVoiceForegroundService()
                delay(250L)
            }
            _wakeWordTrainState.value = WakeWordTrainUiState(isVisible = true)
        }
    }

    fun captureNextTrainingSample() {
        val current = _wakeWordTrainState.value
        if (current.isCapturing || current.capturedSamples.size >= current.totalSteps) return

        viewModelScope.launch {
            _wakeWordTrainState.update {
                it.copy(
                    isCapturing = true,
                    statusMessage = "Mendengarkan ucapan ke-${it.capturedSamples.size + 1}..."
                )
            }
            val res = speechRecognizerWakeEngine.captureCommandOnce(6000L)
            res.onSuccess { text ->
                val norm = WakeWordMatcher.normalize(text)
                if (norm.length < 4) {
                    _wakeWordTrainState.update {
                        it.copy(
                            isCapturing = false,
                            statusMessage = "Ucapan terlalu pendek (\"$text\"). Coba ucapkan lagi 'Halo MasGum'."
                        )
                    }
                } else {
                    _wakeWordTrainState.update {
                        val updated = it.capturedSamples + norm
                        val done = updated.size >= it.totalSteps
                        it.copy(
                            isCapturing = false,
                            capturedSamples = updated,
                            statusMessage = if (done) {
                                "5 sampel selesai! Tekan Simpan Alias untuk menerapkan."
                            } else {
                                "Terekam: \"$norm\". Lanjut ke ucapan ke-${updated.size + 1}."
                            }
                        )
                    }
                }
            }.onFailure { err ->
                _wakeWordTrainState.update {
                    it.copy(
                        isCapturing = false,
                        statusMessage = err.localizedMessage ?: "Tidak terdengar jelas, silakan coba lagi."
                    )
                }
            }
        }
    }

    fun finishTrainingAndSave() {
        val samples = _wakeWordTrainState.value.capturedSamples
            .map { WakeWordMatcher.normalize(it) }
            .filter { it.length >= 4 }
            .distinct()
        viewModelScope.launch {
            val merged = (uiState.value.preferences.wakeWordAliases + samples).distinct()
            preferencesRepository.setWakeWordAliases(merged)
            _wakeWordTrainState.value = WakeWordTrainUiState(isVisible = false)
            _snackbarMessages.tryEmit("${samples.size} variasi ucapan disimpan ke daftar kata pemicu.")
            restore24hServiceIfNeeded()
        }
    }

    fun cancelWakeWordTraining() {
        _wakeWordTrainState.value = WakeWordTrainUiState(isVisible = false)
        restore24hServiceIfNeeded()
    }

    fun consumeVoiceLaunchAction(action: VoiceLaunchAction) {
        when (action) {
            VoiceLaunchAction.ListenNow -> {
                val hasMic = ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                openVoiceSheetAndListen(canListen = hasMic)
                voiceAppIntentDispatcher.consume()
            }
            VoiceLaunchAction.Resume24hVoice -> {
                activate24hVoiceMode()
                voiceAppIntentDispatcher.consume()
            }
            is VoiceLaunchAction.ConfirmSensitive -> {
                voiceAppIntentDispatcher.consume()
                viewModelScope.launch {
                    val roomDevices = repository.devices.first()
                    val targetDevice = (roomDevices + uiState.value.demoDevices)
                        .distinctBy { it.id }
                        .firstOrNull { it.id == action.deviceId }
                    if (targetDevice != null) {
                        val isDemo = targetDevice.metadata["demo"] == "true"
                        _pendingSecurityAction.value = when (action.actionType) {
                            VoiceNotificationHelper.SENSITIVE_VIEW_CCTV ->
                                PendingSecurityAction.OpenCameraLiveView(targetDevice)
                            VoiceNotificationHelper.SENSITIVE_UNLOCK_DOOR ->
                                PendingSecurityAction.DeviceCommand(
                                    device = targetDevice,
                                    command = Command.SetLock(false),
                                    sourceLabel = "Suara (24 jam)",
                                    isDemo = isDemo
                                )
                            else ->
                                PendingSecurityAction.DeviceCommand(
                                    device = targetDevice,
                                    command = Command.SetOpenClose(true),
                                    sourceLabel = "Suara (24 jam)",
                                    isDemo = isDemo
                                )
                        }
                    } else {
                        _snackbarMessages.tryEmit("Perangkat untuk konfirmasi keamanan tidak ditemukan.")
                    }
                }
            }
        }
    }

    private fun restore24hServiceIfNeeded() {
        if (shouldRestore24hServiceAfterTestOrTrain &&
            uiState.value.preferences.voiceControlMode == VoiceControlMode.ALWAYS_ON_24H
        ) {
            shouldRestore24hServiceAfterTestOrTrain = false
            start24hVoiceForegroundService()
        } else {
            shouldRestore24hServiceAfterTestOrTrain = false
        }
    }

    fun start24hVoiceForegroundService() {
        val intent = Intent(appContext, VoiceWakeForegroundService::class.java).apply {
            action = VoiceWakeForegroundService.ACTION_START
        }
        ContextCompat.startForegroundService(appContext, intent)
    }

    private fun stop24hVoiceForegroundService() {
        appContext.stopService(Intent(appContext, VoiceWakeForegroundService::class.java))
    }

    fun notifyMessage(msg: String) {
        _snackbarMessages.tryEmit(msg)
    }

    override fun onCleared() {
        super.onCleared()
        wakeTestJob?.cancel()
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
                    Capability.InputSource(listOf("HDMI_1", "HDMI_2", "HDMI_3", "AV_1")),
                    Capability.RemoteKeys,
                    Capability.Touchpad,
                    Capability.AppLauncher,
                    Capability.TextInput,
                    Capability.ChannelControl,
                    Capability.MediaControl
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

    private companion object {
        val DEMO_TV_APPS = listOf(
            TvApp(id = "netflix", title = "Netflix"),
            TvApp(id = "youtube.leanback.v4", title = "YouTube"),
            TvApp(id = "amazon", title = "Prime Video"),
            TvApp(id = "com.disney.disneyplus-prod", title = "Disney+ Hotstar"),
            TvApp(id = "spotify-beehive", title = "Spotify"),
            TvApp(id = "com.vidio.android.tv", title = "Vidio")
        )
    }
}
