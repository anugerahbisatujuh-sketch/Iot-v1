package com.masgumai.iot.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pengelola notifikasi resmi untuk Mode Suara 24 Jam:
 * - Notifikasi permanen berprioritas rendah dengan aksi "Jeda 1 jam" dan "Matikan"
 * - Notifikasi lanjutan pasca-boot / berhenti tak terduga ("Ketuk untuk melanjutkan mode suara")
 * - Notifikasi berprioritas tinggi untuk konfirmasi biometrik perintah sensitif
 */
@Singleton
class VoiceNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val manager: NotificationManager?
        get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    fun ensureChannels() {
        val mgr = manager ?: return
        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING_ID,
            context.getString(R.string.voice_notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Status mendengarkan 'Halo MasGum' di latar belakang"
            setShowBadge(false)
        }

        val alertChannel = NotificationChannel(
            CHANNEL_ALERT_ID,
            context.getString(R.string.voice_alert_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Konfirmasi keamanan biometrik atau pemberitahuan layanan suara"
        }

        mgr.createNotificationChannel(ongoingChannel)
        mgr.createNotificationChannel(alertChannel)
    }

    fun buildOngoingNotification(
        isListening: Boolean,
        isPaused: Boolean,
        statusDetail: String
    ): Notification {
        ensureChannels()

        val openAppIntent = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseOrResumeIntent = PendingIntent.getBroadcast(
            context,
            101,
            Intent(context, VoiceServiceActionReceiver::class.java).apply {
                action = if (isPaused) VoiceServiceActionReceiver.ACTION_RESUME_NOW else VoiceServiceActionReceiver.ACTION_PAUSE_1H
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val turnOffIntent = PendingIntent.getBroadcast(
            context,
            102,
            Intent(context, VoiceServiceActionReceiver::class.java).apply {
                action = VoiceServiceActionReceiver.ACTION_TURN_OFF
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when {
            isPaused -> "MasGum dijeda"
            isListening -> "MasGum mendengarkan. Katakan 'Halo MasGum'"
            else -> "Mode Suara 24 Jam"
        }

        return NotificationCompat.Builder(context, CHANNEL_ONGOING_ID)
            .setSmallIcon(R.drawable.ic_tile_mic)
            .setContentTitle(title)
            .setContentText(statusDetail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(
                0,
                if (isPaused) "Lanjutkan" else "Jeda 1 jam",
                pauseOrResumeIntent
            )
            .addAction(
                0,
                "Matikan",
                turnOffIntent
            )
            .build()
    }

    fun showResumePromptNotification(unexpectedStop: Boolean) {
        ensureChannels()
        val mgr = manager ?: return

        val resumeIntent = PendingIntent.getActivity(
            context,
            201,
            Intent(context, MainActivity::class.java).apply {
                action = ACTION_RESUME_24H_VOICE
                putExtra(EXTRA_RESUME_24H_VOICE, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (unexpectedStop) {
            "Mode suara berhenti. Ketuk untuk melanjutkan"
        } else {
            "Ketuk untuk melanjutkan mode suara"
        }
        val body = if (unexpectedStop) {
            "Layanan pendengar 'Halo MasGum' terhenti di latar belakang. Ketuk untuk mengaktifkan kembali."
        } else {
            "Aturan sistem Android memerlukan ketukan Anda untuk melanjutkan mendengarkan 'Halo MasGum' setelah perangkat menyala."
        }

        val notif = NotificationCompat.Builder(context, CHANNEL_ALERT_ID)
            .setSmallIcon(R.drawable.ic_tile_mic)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(resumeIntent)
            .build()

        mgr.notify(NOTIF_RESUME_PROMPT_ID, notif)
    }

    fun showSensitiveCommandNotification(
        deviceId: String,
        title: String,
        body: String,
        actionType: String
    ) {
        ensureChannels()
        val mgr = manager ?: return

        val confirmIntent = PendingIntent.getActivity(
            context,
            deviceId.hashCode(),
            Intent(context, MainActivity::class.java).apply {
                action = ACTION_CONFIRM_SENSITIVE_VOICE
                putExtra(EXTRA_SENSITIVE_DEVICE_ID, deviceId)
                putExtra(EXTRA_SENSITIVE_ACTION_TYPE, actionType)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ALERT_ID)
            .setSmallIcon(R.drawable.ic_tile_mic)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(confirmIntent)
            .build()

        mgr.notify(NOTIF_SENSITIVE_BASE_ID + (deviceId.hashCode() and 0xFF), notif)
    }

    fun cancelOngoingAndPrompts() {
        manager?.cancel(NOTIF_ONGOING_ID)
        manager?.cancel(NOTIF_RESUME_PROMPT_ID)
    }

    companion object {
        const val CHANNEL_ONGOING_ID = "masgum_voice_24h_channel"
        const val CHANNEL_ALERT_ID = "masgum_voice_alert_channel"
        const val NOTIF_ONGOING_ID = 7001
        const val NOTIF_RESUME_PROMPT_ID = 7002
        const val NOTIF_SENSITIVE_BASE_ID = 7100

        const val ACTION_VOICE_LISTEN = "com.masgumai.iot.ACTION_VOICE_LISTEN"
        const val ACTION_RESUME_24H_VOICE = "com.masgumai.iot.ACTION_RESUME_24H_VOICE"
        const val ACTION_CONFIRM_SENSITIVE_VOICE = "com.masgumai.iot.ACTION_CONFIRM_SENSITIVE_VOICE"

        const val EXTRA_RESUME_24H_VOICE = "extra_resume_24h_voice"
        const val EXTRA_SENSITIVE_DEVICE_ID = "extra_sensitive_device_id"
        const val EXTRA_SENSITIVE_ACTION_TYPE = "extra_sensitive_action_type"

        const val SENSITIVE_OPEN_GATE = "open_gate"
        const val SENSITIVE_UNLOCK_DOOR = "unlock_door"
        const val SENSITIVE_VIEW_CCTV = "view_cctv"
    }
}
