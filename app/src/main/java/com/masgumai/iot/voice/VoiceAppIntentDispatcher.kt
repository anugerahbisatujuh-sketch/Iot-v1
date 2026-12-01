package com.masgumai.iot.voice

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed class VoiceLaunchAction {
    data object ListenNow : VoiceLaunchAction()
    data object Resume24hVoice : VoiceLaunchAction()
    data class ConfirmSensitive(
        val deviceId: String,
        val actionType: String
    ) : VoiceLaunchAction()
}

/**
 * Meneruskan intent peluncuran suara dari App Shortcut, Quick Settings Tile,
 * maupun notifikasi konfirmasi biometrik ke lapisan Compose / ViewModel.
 */
@Singleton
class VoiceAppIntentDispatcher @Inject constructor() {

    private val _pendingAction = MutableStateFlow<VoiceLaunchAction?>(null)
    val pendingAction: StateFlow<VoiceLaunchAction?> = _pendingAction.asStateFlow()

    fun dispatch(intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            VoiceNotificationHelper.ACTION_VOICE_LISTEN -> {
                _pendingAction.value = VoiceLaunchAction.ListenNow
            }
            VoiceNotificationHelper.ACTION_RESUME_24H_VOICE -> {
                _pendingAction.value = VoiceLaunchAction.Resume24hVoice
            }
            VoiceNotificationHelper.ACTION_CONFIRM_SENSITIVE_VOICE -> {
                val deviceId = intent.getStringExtra(VoiceNotificationHelper.EXTRA_SENSITIVE_DEVICE_ID)
                    .orEmpty()
                val actionType = intent.getStringExtra(VoiceNotificationHelper.EXTRA_SENSITIVE_ACTION_TYPE)
                    .orEmpty()
                if (deviceId.isNotBlank() && actionType.isNotBlank()) {
                    _pendingAction.value = VoiceLaunchAction.ConfirmSensitive(deviceId, actionType)
                }
            }
        }
    }

    fun consume() {
        _pendingAction.value = null
    }
}
