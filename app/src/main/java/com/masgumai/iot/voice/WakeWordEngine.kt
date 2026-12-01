package com.masgumai.iot.voice

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

enum class WakeWordEngineType(val id: String, val displayName: String) {
    SPEECH_RECOGNIZER_ON_DEVICE("speech_on_device", "Android On-Device SpeechRecognizer"),
    OPEN_WAKE_WORD_ONNX("openwakeword_onnx", "OpenWakeWord ONNX (Titik Ekstensi)")
}

sealed class WakeEvent {
    data class Detected(
        val matchedAlias: String,
        val fullTranscript: String,
        val trailingCommand: String?
    ) : WakeEvent()

    data class TranscriptUpdate(
        val text: String,
        val isFinal: Boolean
    ) : WakeEvent()

    data class RmsChanged(
        val rmsDb: Float
    ) : WakeEvent()

    data class StateChanged(
        val isListening: Boolean,
        val statusNote: String
    ) : WakeEvent()

    data class Error(
        val code: Int,
        val message: String,
        val micBusyOrUnavailable: Boolean = false
    ) : WakeEvent()

    data class AvailabilityError(
        val reason: String
    ) : WakeEvent()
}

/**
 * Antarmuka pluggable untuk mesin pendeteksi kata pemicu ("Halo MasGum").
 * Memungkinkan penambahan engine lokal lain (mis. OpenWakeWord ONNX) tanpa mengubah layanan latar.
 */
interface WakeWordEngine {
    val type: WakeWordEngineType
    val isOnDeviceOnly: Boolean
    val events: Flow<WakeEvent>

    fun start(aliases: List<String>)
    fun stop()
    fun updateAliases(aliases: List<String>)
}

/**
 * Titik ekstensi yang disiapkan untuk integrasi OpenWakeWord berbasis ONNX Runtime di masa mendatang.
 * Belum diimplementasikan sekarang; default aplikasi memakai [SpeechRecognizerWakeEngine].
 */
class OpenWakeWordOnnxPlaceholderEngine : WakeWordEngine {
    override val type: WakeWordEngineType = WakeWordEngineType.OPEN_WAKE_WORD_ONNX
    override val isOnDeviceOnly: Boolean = true
    override val events: Flow<WakeEvent> = emptyFlow()

    override fun start(aliases: List<String>) {
        // Titik ekstensi untuk model OpenWakeWord (.onnx) di versi mendatang
    }

    override fun stop() = Unit

    override fun updateAliases(aliases: List<String>) = Unit
}
