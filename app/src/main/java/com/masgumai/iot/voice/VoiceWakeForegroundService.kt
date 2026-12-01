package com.masgumai.iot.voice

import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import com.masgumai.iot.core.driver.DriverRegistry
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.data.preferences.UserPreferences
import com.masgumai.iot.data.preferences.UserPreferencesRepository
import com.masgumai.iot.data.preferences.VoiceControlMode
import com.masgumai.iot.data.repository.SmartHomeRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground Service khusus Mode Suara 24 Jam ("Halo MasGum").
 * HANYA boleh dimulai dari aksi pengguna saat aplikasi terlihat (aturan Android 14+).
 */
@AndroidEntryPoint
class VoiceWakeForegroundService : Service() {

    @Inject lateinit var preferencesRepository: UserPreferencesRepository
    @Inject lateinit var repository: SmartHomeRepository
    @Inject lateinit var driverRegistry: DriverRegistry
    @Inject lateinit var voiceCommandParser: VoiceCommandParser
    @Inject lateinit var wakeWordEngine: SpeechRecognizerWakeEngine
    @Inject lateinit var ttsFeedbackManager: VoiceTtsFeedbackManager
    @Inject lateinit var notificationHelper: VoiceNotificationHelper

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var latestPrefs = UserPreferences()
    private var isWifiConnected = false
    private var isCharging = false
    private var isMicOccupiedExternally = false
    private var isProcessingWakeInteraction = false
    private var cooldownUntilMillis = 0L
    private var expectedStop = false

    private var tickerJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var batteryReceiver: BroadcastReceiver? = null
    private var audioRecordingCallback: AudioManager.AudioRecordingCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notificationHelper.ensureChannels()
        registerSystemMonitors()
        observePreferencesAndEvents()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Jika sistem me-restart service tanpa intent (null) setelah process kill pada Android 14+,
        // jangan paksa mulai mikrofon di latar; tampilkan notifikasi ketuk untuk melanjutkan.
        if (intent == null) {
            expectedStop = true
            serviceScope.launch {
                preferencesRepository.updateVoiceServiceStatus(
                    isRunning = false,
                    stateLabel = "Berhenti",
                    lastReason = "Dihentikan oleh sistem; ketuk notifikasi untuk melanjutkan"
                )
                notificationHelper.showResumePromptNotification(unexpectedStop = true)
                stopSelf()
            }
            return START_NOT_STICKY
        }

        if (intent.action == ACTION_STOP) {
            expectedStop = true
            serviceScope.launch {
                preferencesRepository.updateVoiceServiceStatus(
                    isRunning = false,
                    stateLabel = "Berhenti",
                    lastReason = "Dimatikan oleh pengguna"
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val initialNotification = notificationHelper.buildOngoingNotification(
            isListening = true,
            isPaused = false,
            statusDetail = "Menyiapkan pengenalan on-device..."
        )
        ServiceCompat.startForeground(
            this,
            VoiceNotificationHelper.NOTIF_ONGOING_ID,
            initialNotification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        )

        serviceScope.launch {
            latestPrefs = preferencesRepository.preferences.first()
            evaluateAndApplyListeningState()
        }

        return START_NOT_STICKY
    }

    private fun observePreferencesAndEvents() {
        serviceScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                latestPrefs = prefs
                wakeWordEngine.updateAliases(prefs.wakeWordAliases)
                if (prefs.voiceControlMode != VoiceControlMode.ALWAYS_ON_24H) {
                    expectedStop = true
                    wakeWordEngine.stop()
                    preferencesRepository.updateVoiceServiceStatus(
                        isRunning = false,
                        stateLabel = "Berhenti",
                        lastReason = "Berpindah ke Mode Manual"
                    )
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    evaluateAndApplyListeningState()
                }
            }
        }

        serviceScope.launch {
            wakeWordEngine.events.collect { event ->
                when (event) {
                    is WakeEvent.Detected -> handleWakeDetected(event)
                    is WakeEvent.AvailabilityError -> {
                        expectedStop = true
                        preferencesRepository.setVoiceControlMode(VoiceControlMode.MANUAL)
                        preferencesRepository.updateVoiceServiceStatus(
                            isRunning = false,
                            stateLabel = "Berhenti",
                            lastReason = event.reason
                        )
                        notificationHelper.showResumePromptNotification(unexpectedStop = true)
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                    is WakeEvent.Error -> {
                        if (event.micBusyOrUnavailable) {
                            isMicOccupiedExternally = true
                            evaluateAndApplyListeningState()
                            serviceScope.launch {
                                delay(4000L)
                                refreshExternalMicContention()
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }

        tickerJob = serviceScope.launch {
            while (true) {
                delay(20_000L)
                refreshExternalMicContention()
                evaluateAndApplyListeningState()
            }
        }
    }

    private suspend fun evaluateAndApplyListeningState() {
        if (expectedStop || isProcessingWakeInteraction) return
        val now = System.currentTimeMillis()
        if (now < cooldownUntilMillis) return

        refreshExternalMicContention()
        val condition = VoiceConditionEvaluator.evaluate(
            preferences = latestPrefs,
            isWifiConnected = isWifiConnected,
            isCharging = isCharging,
            nowMillis = now
        )

        val canListen = condition.allowed && !isMicOccupiedExternally
        if (canListen) {
            wakeWordEngine.start(latestPrefs.wakeWordAliases)
            updateNotification(
                isListening = true,
                isPaused = false,
                detail = "Pengenalan on-device aktif (id-ID)"
            )
            preferencesRepository.updateVoiceServiceStatus(
                isRunning = true,
                stateLabel = "Berjalan",
                lastReason = "Aktif mendengarkan 'Halo MasGum'"
            )
        } else {
            wakeWordEngine.stop()
            val detail = when {
                isMicOccupiedExternally -> "Dijeda: mikrofon dipakai aplikasi lain atau panggilan"
                else -> condition.waitingReason ?: condition.statusLabel
            }
            val label = if (isMicOccupiedExternally) "Dijeda (Mikrofon Sibuk)" else condition.statusLabel
            updateNotification(
                isListening = false,
                isPaused = true,
                detail = detail
            )
            preferencesRepository.updateVoiceServiceStatus(
                isRunning = true,
                stateLabel = label,
                lastReason = detail
            )
        }
    }

    private fun handleWakeDetected(event: WakeEvent.Detected) {
        val now = System.currentTimeMillis()
        if (isProcessingWakeInteraction || now < cooldownUntilMillis) return

        isProcessingWakeInteraction = true
        serviceScope.launch {
            try {
                // Hentikan recognizer agar tidak memicu dirinya sendiri
                wakeWordEngine.stop()
                ttsFeedbackManager.playWakeFeedback(
                    beep = latestPrefs.voiceBeepEnabled,
                    vibrate = latestPrefs.voiceVibrateEnabled
                )

                val commandText = if (!event.trailingCommand.isNullOrBlank()) {
                    event.trailingCommand
                } else {
                    updateNotification(
                        isListening = true,
                        isPaused = false,
                        detail = "Menunggu perintah Anda (maks 7 detik)..."
                    )
                    delay(200L)
                    wakeWordEngine.captureCommandOnce(7000L).getOrNull().orEmpty()
                }

                if (commandText.isNotBlank()) {
                    executeParsedCommandText(commandText)
                }
            } finally {
                // Jeda 2 detik agar tidak terpicu berulang atau oleh gema TTS
                cooldownUntilMillis = System.currentTimeMillis() + 2000L
                delay(2000L)
                isProcessingWakeInteraction = false
                evaluateAndApplyListeningState()
            }
        }
    }

    private suspend fun executeParsedCommandText(commandText: String) {
        val devices = repository.devices.first()
        val rooms = repository.rooms.first()
        val parsedList = voiceCommandParser.parseCompound(commandText, devices, rooms)

        val spokenParts = mutableListOf<String>()
        var hasSensitive = false

        for (parsed in parsedList) {
            when (parsed) {
                is VoiceParseResult.Matched -> {
                    val driver = driverRegistry.getDriver(parsed.device.driverId)
                    if (SensitiveVoiceCommandGuard.isSensitiveFromBackground(parsed.device, parsed.command, driver)) {
                        hasSensitive = true
                        val actionType = when {
                            parsed.device.type == DeviceType.CAMERA -> VoiceNotificationHelper.SENSITIVE_VIEW_CCTV
                            parsed.command is Command.SetLock -> VoiceNotificationHelper.SENSITIVE_UNLOCK_DOOR
                            else -> VoiceNotificationHelper.SENSITIVE_OPEN_GATE
                        }
                        notificationHelper.showSensitiveCommandNotification(
                            deviceId = parsed.device.id,
                            title = SensitiveVoiceCommandGuard.notificationTitleFor(parsed.device, parsed.command),
                            body = SensitiveVoiceCommandGuard.notificationBodyFor(parsed.device, parsed.command),
                            actionType = actionType
                        )
                        repository.recordHistory(
                            device = parsed.device,
                            command = parsed.command,
                            source = "Suara (24 jam)",
                            success = false,
                            errorMessage = "Memerlukan konfirmasi biometrik melalui notifikasi"
                        )
                    } else {
                        val res = repository.executeCommand(
                            device = parsed.device,
                            command = parsed.command,
                            source = "Suara (24 jam)"
                        )
                        if (res.isSuccess) {
                            spokenParts += ttsFeedbackManager.buildBriefConfirmation(parsed.device.name, parsed.command)
                        }
                    }
                }
                else -> Unit
            }
        }

        if (latestPrefs.voiceTtsResponseEnabled) {
            val reply = when {
                spokenParts.isNotEmpty() && hasSensitive ->
                    "${spokenParts.first()}. Perintah sensitif butuh konfirmasi biometrik di notifikasi."
                spokenParts.isNotEmpty() -> spokenParts.joinToString(". ")
                hasSensitive -> "Perintah sensitif memerlukan konfirmasi biometrik. Ketuk notifikasi."
                else -> ""
            }
            if (reply.isNotBlank()) {
                ttsFeedbackManager.speakAndWait(reply)
            }
        }
    }

    private fun refreshExternalMicContention() {
        val audioMgr = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val inCallMode = audioMgr.mode == AudioManager.MODE_IN_CALL ||
            audioMgr.mode == AudioManager.MODE_IN_COMMUNICATION ||
            audioMgr.mode == AudioManager.MODE_RINGTONE
        val configs = runCatching { audioMgr.activeRecordingConfigurations }.getOrDefault(emptyList())
        val externalRecording = if (wakeWordEngine.isSessionActive) {
            configs.size > 1
        } else {
            configs.isNotEmpty()
        }
        isMicOccupiedExternally = inCallMode || externalRecording
    }

    private fun registerSystemMonitors() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm != null) {
            val activeCaps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            isWifiConnected = activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    isWifiConnected = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    serviceScope.launch { evaluateAndApplyListeningState() }
                }

                override fun onLost(network: Network) {
                    val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
                    isWifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                    serviceScope.launch { evaluateAndApplyListeningState() }
                }
            }
            runCatching {
                cm.registerNetworkCallback(NetworkRequest.Builder().build(), cb)
                networkCallback = cb
            }
        }

        val batStatus = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        isCharging = isChargingIntent(batStatus)
        val batRx = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val chargingNow = isChargingIntent(intent)
                if (chargingNow != isCharging) {
                    isCharging = chargingNow
                    serviceScope.launch { evaluateAndApplyListeningState() }
                }
            }
        }
        registerReceiver(batRx, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        batteryReceiver = batRx

        val audioMgr = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val recCb = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
                serviceScope.launch {
                    val prev = isMicOccupiedExternally
                    refreshExternalMicContention()
                    if (prev != isMicOccupiedExternally) {
                        evaluateAndApplyListeningState()
                    }
                }
            }
        }
        audioMgr?.registerAudioRecordingCallback(recCb, Handler(Looper.getMainLooper()))
        audioRecordingCallback = recCb
    }

    private fun isChargingIntent(intent: Intent?): Boolean {
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun updateNotification(isListening: Boolean, isPaused: Boolean, detail: String) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        mgr.notify(
            VoiceNotificationHelper.NOTIF_ONGOING_ID,
            notificationHelper.buildOngoingNotification(isListening, isPaused, detail)
        )
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        networkCallback?.let { cb ->
            runCatching {
                (getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager)?.unregisterNetworkCallback(cb)
            }
        }
        batteryReceiver?.let { rx -> runCatching { unregisterReceiver(rx) } }
        audioRecordingCallback?.let { cb ->
            runCatching {
                (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.unregisterAudioRecordingCallback(cb)
            }
        }

        wakeWordEngine.stop()
        ttsFeedbackManager.shutdown()

        if (!expectedStop && latestPrefs.voiceControlMode == VoiceControlMode.ALWAYS_ON_24H) {
            notificationHelper.showResumePromptNotification(unexpectedStop = true)
            CoroutineScope(Dispatchers.IO).launch {
                preferencesRepository.updateVoiceServiceStatus(
                    isRunning = false,
                    stateLabel = "Berhenti tak terduga",
                    lastReason = "Layanan berhenti di latar belakang. Ketuk notifikasi untuk melanjutkan."
                )
            }
        }

        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.masgumai.iot.voice.ACTION_START_24H"
        const val ACTION_STOP = "com.masgumai.iot.voice.ACTION_STOP_24H"
    }
}
