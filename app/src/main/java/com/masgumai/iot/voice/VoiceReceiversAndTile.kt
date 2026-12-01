package com.masgumai.iot.voice

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.masgumai.iot.data.preferences.UserPreferencesRepository
import com.masgumai.iot.data.preferences.VoiceControlMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Receiver BOOT_COMPLETED & MY_PACKAGE_REPLACED.
 * Sesuai aturan Android 14+, receiver ini TIDAK BOLEH memulai layanan mikrofon di latar belakang;
 * cukup menampilkan notifikasi "Ketuk untuk melanjutkan mode suara" jika Mode 24 Jam sedang aktif.
 */
@AndroidEntryPoint
class VoiceBootReceiver : BroadcastReceiver() {

    @Inject lateinit var preferencesRepository: UserPreferencesRepository
    @Inject lateinit var notificationHelper: VoiceNotificationHelper

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = preferencesRepository.preferences.first()
                if (prefs.voiceControlMode == VoiceControlMode.ALWAYS_ON_24H) {
                    preferencesRepository.updateVoiceServiceStatus(
                        isRunning = false,
                        stateLabel = "Menunggu Lanjutkan",
                        lastReason = "Perangkat baru dinyalakan ulang; ketuk notifikasi untuk melanjutkan"
                    )
                    notificationHelper.showResumePromptNotification(unexpectedStop = false)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/**
 * Receiver aksi dari notifikasi layanan suara ("Jeda 1 jam", "Lanjutkan", "Matikan").
 */
@AndroidEntryPoint
class VoiceServiceActionReceiver : BroadcastReceiver() {

    @Inject lateinit var preferencesRepository: UserPreferencesRepository

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_PAUSE_15M -> {
                        preferencesRepository.setVoicePausedUntilMillis(System.currentTimeMillis() + 15 * 60_000L)
                    }
                    ACTION_PAUSE_1H -> {
                        preferencesRepository.setVoicePausedUntilMillis(System.currentTimeMillis() + 60 * 60_000L)
                    }
                    ACTION_RESUME_NOW -> {
                        preferencesRepository.setVoicePausedUntilMillis(0L)
                    }
                    ACTION_TURN_OFF -> {
                        preferencesRepository.setVoiceControlMode(VoiceControlMode.MANUAL)
                        preferencesRepository.updateVoiceServiceStatus(
                            isRunning = false,
                            stateLabel = "Berhenti",
                            lastReason = "Dimatikan dari notifikasi"
                        )
                        context.stopService(Intent(context, VoiceWakeForegroundService::class.java))
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_PAUSE_15M = "com.masgumai.iot.voice.ACTION_PAUSE_15M"
        const val ACTION_PAUSE_1H = "com.masgumai.iot.voice.ACTION_PAUSE_1H"
        const val ACTION_RESUME_NOW = "com.masgumai.iot.voice.ACTION_RESUME_NOW"
        const val ACTION_TURN_OFF = "com.masgumai.iot.voice.ACTION_TURN_OFF"
    }
}

/**
 * Quick Settings Tile "Bicara ke MasGum" untuk Mode Manual maupun akses cepat.
 * Menjalankan MainActivity langsung dalam kondisi mendengarkan perintah suara.
 */
class QuickTalkTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = "Bicara ke MasGum"
            contentDescription = "Buka IoT by MasGum.Ai dan langsung dengarkan perintah suara"
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            action = VoiceNotificationHelper.ACTION_VOICE_LISTEN
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                301,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
