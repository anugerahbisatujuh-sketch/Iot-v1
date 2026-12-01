package com.masgumai.iot.voice

import com.masgumai.iot.core.driver.DeviceDriver
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.data.preferences.UserPreferences
import com.masgumai.iot.data.preferences.VoiceControlMode
import java.util.Calendar

data class VoiceConditionResult(
    val allowed: Boolean,
    val statusLabel: String,
    val waitingReason: String? = null
)

/**
 * Evaluator murni Kotlin untuk syarat hemat daya Mode Suara 24 Jam
 * (hanya WiFi, hanya mengisi daya, jadwal aktif, dan jeda sementara).
 */
object VoiceConditionEvaluator {

    fun evaluate(
        preferences: UserPreferences,
        isWifiConnected: Boolean,
        isCharging: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        currentMinutesOfDay: Int = currentLocalMinutesOfDay(nowMillis)
    ): VoiceConditionResult {
        if (preferences.voiceControlMode != VoiceControlMode.ALWAYS_ON_24H) {
            return VoiceConditionResult(
                allowed = false,
                statusLabel = "Mode Manual",
                waitingReason = "Mode Suara 24 Jam tidak aktif"
            )
        }

        if (preferences.voicePausedUntilMillis > nowMillis) {
            return VoiceConditionResult(
                allowed = false,
                statusLabel = "Dijeda sementara",
                waitingReason = "Dijeda oleh pengguna hingga ${formatClockMinutesFromEpoch(preferences.voicePausedUntilMillis)}"
            )
        }

        if (preferences.voiceOnlyOnWifi && !isWifiConnected) {
            return VoiceConditionResult(
                allowed = false,
                statusLabel = "Menunggu WiFi",
                waitingReason = "Opsi hemat daya aktif: hanya mendengarkan saat terhubung WiFi"
            )
        }

        if (preferences.voiceOnlyWhileCharging && !isCharging) {
            return VoiceConditionResult(
                allowed = false,
                statusLabel = "Menunggu Pengisian Daya",
                waitingReason = "Opsi hemat daya aktif: hanya mendengarkan saat HP diisi daya"
            )
        }

        if (preferences.voiceScheduleEnabled &&
            !isWithinSchedule(
                currentMinutes = currentMinutesOfDay,
                startMinutes = preferences.voiceScheduleStartMinutes,
                endMinutes = preferences.voiceScheduleEndMinutes
            )
        ) {
            val startText = formatMinutes(preferences.voiceScheduleStartMinutes)
            val endText = formatMinutes(preferences.voiceScheduleEndMinutes)
            return VoiceConditionResult(
                allowed = false,
                statusLabel = "Di luar jadwal ($startText–$endText)",
                waitingReason = "Jadwal aktif suara latar $startText–$endText"
            )
        }

        return VoiceConditionResult(
            allowed = true,
            statusLabel = "Berjalan",
            waitingReason = null
        )
    }

    fun isWithinSchedule(
        currentMinutes: Int,
        startMinutes: Int,
        endMinutes: Int
    ): Boolean {
        if (startMinutes == endMinutes) return true
        return if (startMinutes < endMinutes) {
            currentMinutes in startMinutes until endMinutes
        } else {
            // Rentang melewati tengah malam (mis. 22:00 – 06:00)
            currentMinutes >= startMinutes || currentMinutes < endMinutes
        }
    }

    fun formatMinutes(totalMinutes: Int): String {
        val safe = ((totalMinutes % 1440) + 1440) % 1440
        val h = safe / 60
        val m = safe % 60
        return "%02d:%02d".format(h, m)
    }

    private fun currentLocalMinutesOfDay(nowMillis: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    private fun formatClockMinutesFromEpoch(epochMillis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        return "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }
}

/**
 * Penjaga keamanan untuk perintah suara latar belakang (Mode Suara 24 Jam).
 * Perintah sensitif (buka gerbang, buka kunci pintu, lihat CCTV) TIDAK PERNAH dieksekusi langsung
 * di latar belakang — harus dikonfirmasi lewat notifikasi + BiometricPrompt saat app terbuka.
 */
object SensitiveVoiceCommandGuard {

    fun isSensitiveFromBackground(
        device: Device,
        command: Command,
        driver: DeviceDriver? = null
    ): Boolean {
        if (driver?.requiresSecurityConfirmation(command) == true) return true
        if (command is Command.SetOpenClose && command.open) return true
        if (command is Command.SetLock && !command.locked) return true
        if (device.type == DeviceType.CAMERA && command is Command.StartStream) return true
        return false
    }

    fun notificationTitleFor(device: Device, command: Command): String {
        return when {
            device.type == DeviceType.GATE && command is Command.SetOpenClose && command.open ->
                "Konfirmasi buka gerbang"
            device.type == DeviceType.DOOR_LOCK && command is Command.SetLock && !command.locked ->
                "Konfirmasi buka kunci pintu"
            device.type == DeviceType.CAMERA && command is Command.StartStream ->
                "Konfirmasi lihat CCTV"
            else -> "Konfirmasi ${command.describeId()}"
        }
    }

    fun notificationBodyFor(device: Device, command: Command): String {
        return "Ketuk untuk memverifikasi biometrik sebelum menjalankan \"${command.describeId()}\" pada ${device.name}."
    }
}
