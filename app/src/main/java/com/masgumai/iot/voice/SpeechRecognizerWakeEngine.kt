package com.masgumai.iot.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class OnDeviceSpeechSupport(
    val supported: Boolean,
    val needsIndonesianPackDownload: Boolean,
    val reason: String
)

/**
 * Implementasi default [WakeWordEngine] berbasis Android On-Device SpeechRecognizer (id-ID).
 * WAJIB PRIVASI: Hanya menggunakan [SpeechRecognizer.createOnDeviceSpeechRecognizer] dan
 * menolak berjalan jika pengenalan on-device atau paket bahasa Indonesia offline tidak tersedia.
 */
@Singleton
class SpeechRecognizerWakeEngine @Inject constructor(
    @ApplicationContext private val context: Context
) : WakeWordEngine {

    override val type: WakeWordEngineType = WakeWordEngineType.SPEECH_RECOGNIZER_ON_DEVICE
    override val isOnDeviceOnly: Boolean = true

    private val _events = MutableSharedFlow<WakeEvent>(extraBufferCapacity = 32)
    override val events: Flow<WakeEvent> = _events.asSharedFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var running = false

    @Volatile
    private var currentAliases: List<String> = WakeWordMatcher.DEFAULT_ALIASES

    private var recognizer: SpeechRecognizer? = null
    private var restartJob: Job? = null
    private var partialHoldJob: Job? = null
    private var consecutiveFailures = 0

    @Volatile
    var isSessionActive: Boolean = false
        private set

    suspend fun checkOnDeviceIndonesianSupport(): OnDeviceSpeechSupport {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return OnDeviceSpeechSupport(
                supported = false,
                needsIndonesianPackDownload = false,
                reason = "Pengenalan suara on-device memerlukan Android 12 (API 31) atau lebih baru. Gunakan Mode Manual."
            )
        }

        val available = runCatching {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        }.getOrDefault(false)

        if (!available) {
            return OnDeviceSpeechSupport(
                supported = false,
                needsIndonesianPackDownload = true,
                reason = "Pengenalan suara on-device (offline) tidak aktif di perangkat ini. Unduh paket suara offline Bahasa Indonesia di pengaturan sistem atau tetap di Mode Manual."
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val detail = checkTiramisuIndonesianPack()
            if (detail != null) return detail
        }

        return OnDeviceSpeechSupport(
            supported = true,
            needsIndonesianPackDownload = false,
            reason = "Pengenalan suara on-device Bahasa Indonesia (id-ID) siap digunakan."
        )
    }

    private suspend fun checkTiramisuIndonesianPack(): OnDeviceSpeechSupport? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val result = withTimeoutOrNull(2500L) {
            suspendCancellableCoroutine<OnDeviceSpeechSupport?> { cont ->
                mainHandler.post {
                    val tempRecognizer = runCatching {
                        SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    }.getOrNull()

                    if (tempRecognizer == null) {
                        if (cont.isActive) {
                            cont.resume(
                                OnDeviceSpeechSupport(
                                    supported = false,
                                    needsIndonesianPackDownload = true,
                                    reason = "Gagal membuat SpeechRecognizer on-device."
                                )
                            )
                        }
                        return@post
                    }

                    val intent = createIndonesianOnDeviceIntent()
                    val executor = Executors.newSingleThreadExecutor()
                    runCatching {
                        tempRecognizer.checkRecognitionSupport(
                            intent,
                            executor,
                            object : RecognitionSupportCallback {
                                override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                                    val installed = recognitionSupport.installedOnDeviceLanguages
                                    val hasId = installed.any { it.startsWith("id", ignoreCase = true) }
                                    val supportResult = if (hasId) {
                                        OnDeviceSpeechSupport(
                                            supported = true,
                                            needsIndonesianPackDownload = false,
                                            reason = "Paket suara offline Bahasa Indonesia (id-ID) terpasang."
                                        )
                                    } else {
                                        OnDeviceSpeechSupport(
                                            supported = false,
                                            needsIndonesianPackDownload = true,
                                            reason = "Paket suara offline Bahasa Indonesia (id-ID) belum terpasang. Unduh paket Bahasa Indonesia di Layanan Ucapan Google / Pengaturan Bahasa."
                                        )
                                    }
                                    mainHandler.post { runCatching { tempRecognizer.destroy() } }
                                    executor.shutdown()
                                    if (cont.isActive) cont.resume(supportResult)
                                }

                                override fun onError(error: Int) {
                                    mainHandler.post { runCatching { tempRecognizer.destroy() } }
                                    executor.shutdown()
                                    // Jika checkRecognitionSupport tidak didukung vendor, andalkan isOnDeviceRecognitionAvailable
                                    if (cont.isActive) cont.resume(null)
                                }
                            }
                        )
                    }.onFailure {
                        mainHandler.post { runCatching { tempRecognizer.destroy() } }
                        executor.shutdown()
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }
        return result
    }

    override fun start(aliases: List<String>) {
        currentAliases = aliases.ifEmpty { WakeWordMatcher.DEFAULT_ALIASES }
        if (running) return
        running = true
        consecutiveFailures = 0

        scope.launch {
            val support = checkOnDeviceIndonesianSupport()
            if (!support.supported) {
                running = false
                _events.tryEmit(WakeEvent.AvailabilityError(support.reason))
                return@launch
            }
            if (running) {
                startNextShortSession()
            }
        }
    }

    override fun stop() {
        running = false
        restartJob?.cancel()
        restartJob = null
        partialHoldJob?.cancel()
        partialHoldJob = null
        destroyRecognizerOnMain()
        _events.tryEmit(WakeEvent.StateChanged(isListening = false, statusNote = "Dihentikan"))
    }

    override fun updateAliases(aliases: List<String>) {
        currentAliases = aliases.ifEmpty { WakeWordMatcher.DEFAULT_ALIASES }
    }

    /**
     * Membuka satu sesi pengenalan perintah on-device (id-ID) berbatas waktu (default 7 detik)
     * setelah kata pemicu terdeteksi tanpa perintah langsung.
     */
    suspend fun captureCommandOnce(timeoutMs: Long = 7000L): Result<String> {
        val support = checkOnDeviceIndonesianSupport()
        if (!support.supported) {
            return Result.failure(IllegalStateException(support.reason))
        }

        val captured = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Result<String>> { cont ->
                mainHandler.post {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        if (cont.isActive) cont.resume(Result.failure(IllegalStateException("Butuh Android 12+")))
                        return@post
                    }

                    destroyRecognizerOnMainInternal()
                    val cmdRecognizer = runCatching {
                        SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    }.getOrElse { err ->
                        if (cont.isActive) cont.resume(Result.failure(err))
                        return@post
                    }

                    recognizer = cmdRecognizer
                    isSessionActive = true
                    var latestPartial = ""

                    cmdRecognizer.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            _events.tryEmit(WakeEvent.StateChanged(true, "Mendengarkan perintah..."))
                        }

                        override fun onBeginningOfSpeech() = Unit

                        override fun onRmsChanged(rmsdB: Float) {
                            _events.tryEmit(WakeEvent.RmsChanged(rmsdB))
                        }

                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                        override fun onEndOfSpeech() = Unit

                        override fun onError(error: Int) {
                            isSessionActive = false
                            runCatching { cmdRecognizer.destroy() }
                            if (recognizer === cmdRecognizer) recognizer = null
                            if (cont.isActive) {
                                if (latestPartial.isNotBlank()) {
                                    cont.resume(Result.success(latestPartial))
                                } else {
                                    cont.resume(Result.failure(IllegalStateException("Tidak ada perintah terdengar (kode $error)")))
                                }
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            isSessionActive = false
                            val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.trim()
                                .orEmpty()
                            runCatching { cmdRecognizer.destroy() }
                            if (recognizer === cmdRecognizer) recognizer = null
                            if (cont.isActive) {
                                val resolved = best.ifBlank { latestPartial }
                                if (resolved.isNotBlank()) {
                                    _events.tryEmit(WakeEvent.TranscriptUpdate(resolved, isFinal = true))
                                    cont.resume(Result.success(resolved))
                                } else {
                                    cont.resume(Result.failure(IllegalStateException("Perintah kosong")))
                                }
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val partial = partialResults
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.trim()
                                .orEmpty()
                            if (partial.isNotBlank()) {
                                latestPartial = partial
                                _events.tryEmit(WakeEvent.TranscriptUpdate(partial, isFinal = false))
                            }
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    })

                    val intent = createIndonesianOnDeviceIntent(commandWindow = true)
                    runCatching {
                        cmdRecognizer.startListening(intent)
                    }.onFailure { err ->
                        isSessionActive = false
                        runCatching { cmdRecognizer.destroy() }
                        if (recognizer === cmdRecognizer) recognizer = null
                        if (cont.isActive) cont.resume(Result.failure(err))
                    }

                    cont.invokeOnCancellation {
                        mainHandler.post {
                            isSessionActive = false
                            runCatching {
                                cmdRecognizer.stopListening()
                                cmdRecognizer.destroy()
                            }
                            if (recognizer === cmdRecognizer) recognizer = null
                        }
                    }
                }
            }
        }

        return captured ?: Result.failure(IllegalStateException("Waktu tunggu perintah habis (7 detik)"))
    }

    private fun startNextShortSession() {
        if (!running) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

        mainHandler.post {
            if (!running) return@post
            destroyRecognizerOnMainInternal()

            val instance = runCatching {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            }.getOrElse { err ->
                _events.tryEmit(WakeEvent.AvailabilityError(err.localizedMessage ?: "Gagal membuka recognizer on-device"))
                running = false
                return@post
            }

            recognizer = instance
            var handledThisSession = false

            instance.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isSessionActive = true
                    consecutiveFailures = 0
                    _events.tryEmit(WakeEvent.StateChanged(true, "Menunggu kata pemicu"))
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) {
                    _events.tryEmit(WakeEvent.RmsChanged(rmsdB))
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    isSessionActive = false
                    if (!running || handledThisSession) return
                    partialHoldJob?.cancel()

                    val isMicContention = error == SpeechRecognizer.ERROR_AUDIO ||
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS

                    if (isMicContention) {
                        _events.tryEmit(
                            WakeEvent.Error(
                                code = error,
                                message = "Mikrofon sedang dipakai atau tidak tersedia (kode $error)",
                                micBusyOrUnavailable = true
                            )
                        )
                    }

                    val backoffMs = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            consecutiveFailures = 0
                            350L
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_AUDIO -> {
                            consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(4)
                            2000L * consecutiveFailures
                        }
                        else -> {
                            consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(4)
                            800L * consecutiveFailures
                        }
                    }
                    scheduleRestart(backoffMs)
                }

                override fun onResults(results: Bundle?) {
                    isSessionActive = false
                    if (!running || handledThisSession) return
                    partialHoldJob?.cancel()

                    val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val best = candidates.firstOrNull().orEmpty().trim()
                    if (best.isNotBlank()) {
                        _events.tryEmit(WakeEvent.TranscriptUpdate(best, isFinal = true))
                    }

                    val matched = candidates.firstNotNullOfOrNull { text ->
                        WakeWordMatcher.matchAndExtract(text, currentAliases)
                            .takeIf { it.matched }
                            ?.let { text to it }
                    }

                    if (matched != null) {
                        handledThisSession = true
                        destroyRecognizerOnMainInternal()
                        _events.tryEmit(
                            WakeEvent.Detected(
                                matchedAlias = matched.second.matchedAlias.orEmpty(),
                                fullTranscript = matched.first,
                                trailingCommand = matched.second.trailingCommand
                            )
                        )
                    } else {
                        scheduleRestart(350L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!running || handledThisSession) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                        .trim()
                    if (partial.isBlank()) return

                    _events.tryEmit(WakeEvent.TranscriptUpdate(partial, isFinal = false))

                    val match = WakeWordMatcher.matchAndExtract(partial, currentAliases)
                    if (match.matched) {
                        // Tunda sebentar agar hasil final sempat menangkap perintah lanjutan seperti "Halo MasGum, matikan AC"
                        partialHoldJob?.cancel()
                        partialHoldJob = scope.launch {
                            delay(650L)
                            if (running && !handledThisSession) {
                                handledThisSession = true
                                destroyRecognizerOnMainInternal()
                                _events.tryEmit(
                                    WakeEvent.Detected(
                                        matchedAlias = match.matchedAlias.orEmpty(),
                                        fullTranscript = partial,
                                        trailingCommand = match.trailingCommand
                                    )
                                )
                            }
                        }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            runCatching {
                instance.startListening(createIndonesianOnDeviceIntent(commandWindow = false))
            }.onFailure { err ->
                isSessionActive = false
                _events.tryEmit(
                    WakeEvent.Error(
                        code = -1,
                        message = err.localizedMessage ?: "Gagal memulai mendengarkan",
                        micBusyOrUnavailable = true
                    )
                )
                scheduleRestart(2500L)
            }
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        restartJob?.cancel()
        restartJob = scope.launch {
            delay(delayMs)
            if (running) {
                startNextShortSession()
            }
        }
    }

    private fun destroyRecognizerOnMain() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            destroyRecognizerOnMainInternal()
        } else {
            mainHandler.post { destroyRecognizerOnMainInternal() }
        }
    }

    private fun destroyRecognizerOnMainInternal() {
        isSessionActive = false
        runCatching {
            recognizer?.stopListening()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun createIndonesianOnDeviceIntent(commandWindow: Boolean = false): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            if (commandWindow) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }
        }
    }
}
