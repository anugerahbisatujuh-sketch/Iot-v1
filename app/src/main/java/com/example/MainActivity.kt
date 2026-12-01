package com.example

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.masgumai.iot.core.system.HardwareVolumeDirection
import com.masgumai.iot.core.system.HardwareVolumeDispatcher
import com.masgumai.iot.ui.MasGumIotApp
import com.masgumai.iot.voice.VoiceAppIntentDispatcher
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Menggunakan FragmentActivity agar BiometricPrompt dapat menampilkan verifikasi
 * sidik jari, wajah, atau PIN perangkat secara native tanpa Google Play Services.
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var hardwareVolumeDispatcher: HardwareVolumeDispatcher

    @Inject
    lateinit var voiceAppIntentDispatcher: VoiceAppIntentDispatcher

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        voiceAppIntentDispatcher.dispatch(intent)
        setContent {
            MasGumIotApp()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        voiceAppIntentDispatcher.dispatch(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (hardwareVolumeDispatcher.tryDispatchVolume(HardwareVolumeDirection.UP)) {
                    return true
                }
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (hardwareVolumeDispatcher.tryDispatchVolume(HardwareVolumeDirection.DOWN)) {
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
