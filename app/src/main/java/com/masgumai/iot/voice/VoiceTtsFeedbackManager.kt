package com.masgumai.iot.voice

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.masgumai.iot.core.model.Command
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Pengelola efek umpan balik lokal (getar singkat, nada pendek, dan TextToSpeech id-ID).
 * Jika paket suara TTS Bahasa Indonesia tidak tersedia, TTS dilewati dengan aman tanpa error.
 */
@Singleton
class VoiceTtsFeedbackManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var ttsIndonesianAvailable: Boolean = false
    private var initializing: Boolean = false

    fun playWakeFeedback(beep: Boolean, vibrate: Boolean) {
        if (vibrate) {
            runCatching {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                vibrator?.vibrate(VibrationEffect.createOneShot(90L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
        if (beep) {
            runCatching {
                val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
                tone.startTone(ToneGenerator.TONE_PROP_BEEP, 140)
            }
        }
    }

    suspend fun speakAndWait(text: String) {
        if (text.isBlank()) return
        val ready = ensureInitialized()
        if (!ready || !ttsIndonesianAvailable) return

        val engine = tts ?: return
        val utteranceId = "masgum_${UUID.randomUUID().toString().take(8)}"

        withTimeoutOrNull(4500L) {
            suspendCancellableCoroutine { cont ->
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) {
                        if (id == utteranceId && cont.isActive) cont.resume(Unit)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId && cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId && cont.isActive) cont.resume(Unit)
                    }
                })

                val res = runCatching {
                    engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                }.getOrDefault(TextToSpeech.ERROR)
                if (res != TextToSpeech.SUCCESS && cont.isActive) {
                    cont.resume(Unit)
                }
            }
        }
    }

    private suspend fun ensureInitialized(): Boolean {
        if (ttsReady) return ttsIndonesianAvailable
        if (initializing) return false
        initializing = true

        val ok = withTimeoutOrNull(3000L) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    var instance: TextToSpeech? = null
                    instance = TextToSpeech(context) { status ->
                        initializing = false
                        if (status == TextToSpeech.SUCCESS) {
                            val langRes = instance?.setLanguage(Locale("id", "ID")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                            ttsReady = true
                            ttsIndonesianAvailable = langRes != TextToSpeech.LANG_MISSING_DATA &&
                                langRes != TextToSpeech.LANG_NOT_SUPPORTED
                        } else {
                            ttsReady = false
                            ttsIndonesianAvailable = false
                        }
                        if (cont.isActive) cont.resume(ttsIndonesianAvailable)
                    }
                    tts = instance
                }.onFailure {
                    initializing = false
                    ttsReady = false
                    ttsIndonesianAvailable = false
                    if (cont.isActive) cont.resume(false)
                }
            }
        }
        initializing = false
        return ok == true
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady = false
        ttsIndonesianAvailable = false
    }

    fun buildBriefConfirmation(deviceName: String, command: Command): String {
        return when (command) {
            is Command.SetPower -> if (command.on) "Baik, $deviceName dinyalakan" else "Baik, $deviceName dimatikan"
            is Command.SetTemperature -> "Baik, suhu $deviceName diatur ke ${command.celsius} derajat"
            is Command.SetBrightness -> "Baik, kecerahan $deviceName ${command.level} persen"
            is Command.SetMode -> "Baik, mode $deviceName ke ${command.mode}"
            is Command.SetFanSpeed -> "Baik, kipas $deviceName ke ${command.speed}"
            is Command.VolumeUp -> "Baik, volume $deviceName dinaikkan"
            is Command.VolumeDown -> "Baik, volume $deviceName diturunkan"
            is Command.SetMute -> if (command.muted) "Baik, $deviceName dibisukan" else "Baik, suara $deviceName diaktifkan"
            is Command.LaunchApp -> "Baik, membuka ${command.appName ?: command.appId}"
            is Command.SetOpenClose -> if (command.open) "Baik, $deviceName dibuka" else "Baik, $deviceName ditutup"
            is Command.SetLock -> if (command.locked) "Baik, $deviceName dikunci" else "Baik, kunci $deviceName dibuka"
            else -> "Baik, ${command.describeId()}"
        }
    }
}
