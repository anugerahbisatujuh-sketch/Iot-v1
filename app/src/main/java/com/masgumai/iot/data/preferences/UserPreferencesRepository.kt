package com.masgumai.iot.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.masgumai.iot.voice.WakeWordMatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "masgumai_iot_prefs")

enum class ThemeMode(val labelId: String) {
    SYSTEM("Ikuti Sistem"),
    DARK("Mode Gelap"),
    LIGHT("Mode Terang")
}

enum class VoiceControlMode(val labelId: String) {
    MANUAL("Mode Manual"),
    ALWAYS_ON_24H("Suara 24 Jam")
}

data class VoiceServiceStatus(
    val isRunning: Boolean = false,
    val stateLabel: String = "Berhenti",
    val lastReason: String = "Mode Suara 24 Jam belum diaktifkan",
    val updatedMillis: Long = 0L
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val useDynamicColor: Boolean = false,
    val voiceFeedbackEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val capabilitiesChecked: Boolean = false,
    val localNickname: String = "Penghuni Rumah",
    val isDemoMode: Boolean = false,
    val useHardwareVolumeForTvRemote: Boolean = false,
    val requireBiometricForCctv: Boolean = true,
    val blockCctvScreenshots: Boolean = true,
    val voiceControlMode: VoiceControlMode = VoiceControlMode.MANUAL,
    val wakeWordAliases: List<String> = WakeWordMatcher.DEFAULT_ALIASES,
    val voiceBeepEnabled: Boolean = true,
    val voiceVibrateEnabled: Boolean = true,
    val voiceTtsResponseEnabled: Boolean = true,
    val voiceOnlyOnWifi: Boolean = false,
    val voiceOnlyWhileCharging: Boolean = false,
    val voiceScheduleEnabled: Boolean = false,
    val voiceScheduleStartMinutes: Int = 7 * 60,
    val voiceScheduleEndMinutes: Int = 22 * 60,
    val voicePausedUntilMillis: Long = 0L,
    val voiceServiceStatus: VoiceServiceStatus = VoiceServiceStatus()
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val VOICE_FEEDBACK = booleanPreferencesKey("voice_feedback")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val CAPABILITIES_CHECKED = booleanPreferencesKey("capabilities_checked")
        val LOCAL_NICKNAME = stringPreferencesKey("local_nickname")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
        val HARDWARE_VOLUME_TV = booleanPreferencesKey("hardware_volume_tv_remote")
        val REQUIRE_BIOMETRIC_CCTV = booleanPreferencesKey("require_biometric_cctv")
        val BLOCK_CCTV_SCREENSHOTS = booleanPreferencesKey("block_cctv_screenshots")
        val VOICE_CONTROL_MODE = stringPreferencesKey("voice_control_mode")
        val WAKE_WORD_ALIASES_JSON = stringPreferencesKey("wake_word_aliases_json")
        val VOICE_BEEP_ENABLED = booleanPreferencesKey("voice_beep_enabled")
        val VOICE_VIBRATE_ENABLED = booleanPreferencesKey("voice_vibrate_enabled")
        val VOICE_TTS_RESPONSE = booleanPreferencesKey("voice_tts_response")
        val VOICE_ONLY_WIFI = booleanPreferencesKey("voice_only_wifi")
        val VOICE_ONLY_CHARGING = booleanPreferencesKey("voice_only_charging")
        val VOICE_SCHEDULE_ENABLED = booleanPreferencesKey("voice_schedule_enabled")
        val VOICE_SCHEDULE_START_MIN = intPreferencesKey("voice_schedule_start_min")
        val VOICE_SCHEDULE_END_MIN = intPreferencesKey("voice_schedule_end_min")
        val VOICE_PAUSED_UNTIL = longPreferencesKey("voice_paused_until")
        val VOICE_SVC_RUNNING = booleanPreferencesKey("voice_svc_running")
        val VOICE_SVC_STATE_LABEL = stringPreferencesKey("voice_svc_state_label")
        val VOICE_SVC_LAST_REASON = stringPreferencesKey("voice_svc_last_reason")
        val VOICE_SVC_UPDATED = longPreferencesKey("voice_svc_updated")
    }

    val preferences: Flow<UserPreferences> = context.userPrefsDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name
        val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.LIGHT)
        val voiceModeStr = prefs[Keys.VOICE_CONTROL_MODE] ?: VoiceControlMode.MANUAL.name
        val voiceMode = runCatching { VoiceControlMode.valueOf(voiceModeStr) }.getOrDefault(VoiceControlMode.MANUAL)
        val aliasesRaw = prefs[Keys.WAKE_WORD_ALIASES_JSON]
        val aliases = if (!aliasesRaw.isNullOrBlank()) {
            runCatching { json.decodeFromString<List<String>>(aliasesRaw) }
                .getOrDefault(WakeWordMatcher.DEFAULT_ALIASES)
                .ifEmpty { WakeWordMatcher.DEFAULT_ALIASES }
        } else {
            WakeWordMatcher.DEFAULT_ALIASES
        }

        UserPreferences(
            themeMode = themeMode,
            useDynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            voiceFeedbackEnabled = prefs[Keys.VOICE_FEEDBACK] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            capabilitiesChecked = prefs[Keys.CAPABILITIES_CHECKED] ?: false,
            localNickname = prefs[Keys.LOCAL_NICKNAME]?.takeIf { it.isNotBlank() } ?: "Penghuni Rumah",
            isDemoMode = prefs[Keys.DEMO_MODE] ?: false,
            useHardwareVolumeForTvRemote = prefs[Keys.HARDWARE_VOLUME_TV] ?: false,
            requireBiometricForCctv = prefs[Keys.REQUIRE_BIOMETRIC_CCTV] ?: true,
            blockCctvScreenshots = prefs[Keys.BLOCK_CCTV_SCREENSHOTS] ?: true,
            voiceControlMode = voiceMode,
            wakeWordAliases = aliases,
            voiceBeepEnabled = prefs[Keys.VOICE_BEEP_ENABLED] ?: true,
            voiceVibrateEnabled = prefs[Keys.VOICE_VIBRATE_ENABLED] ?: true,
            voiceTtsResponseEnabled = prefs[Keys.VOICE_TTS_RESPONSE] ?: true,
            voiceOnlyOnWifi = prefs[Keys.VOICE_ONLY_WIFI] ?: false,
            voiceOnlyWhileCharging = prefs[Keys.VOICE_ONLY_CHARGING] ?: false,
            voiceScheduleEnabled = prefs[Keys.VOICE_SCHEDULE_ENABLED] ?: false,
            voiceScheduleStartMinutes = prefs[Keys.VOICE_SCHEDULE_START_MIN] ?: (7 * 60),
            voiceScheduleEndMinutes = prefs[Keys.VOICE_SCHEDULE_END_MIN] ?: (22 * 60),
            voicePausedUntilMillis = prefs[Keys.VOICE_PAUSED_UNTIL] ?: 0L,
            voiceServiceStatus = VoiceServiceStatus(
                isRunning = prefs[Keys.VOICE_SVC_RUNNING] ?: false,
                stateLabel = prefs[Keys.VOICE_SVC_STATE_LABEL] ?: "Berhenti",
                lastReason = prefs[Keys.VOICE_SVC_LAST_REASON] ?: "Mode Suara 24 Jam belum diaktifkan",
                updatedMillis = prefs[Keys.VOICE_SVC_UPDATED] ?: 0L
            )
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.userPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setVoiceFeedback(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.VOICE_FEEDBACK] = enabled }
    }

    suspend fun markOnboardingCompleted() {
        context.userPrefsDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = true }
    }

    suspend fun markCapabilitiesChecked() {
        context.userPrefsDataStore.edit { it[Keys.CAPABILITIES_CHECKED] = true }
    }

    suspend fun setLocalNickname(nickname: String) {
        context.userPrefsDataStore.edit { it[Keys.LOCAL_NICKNAME] = nickname.trim().ifBlank { "Penghuni Rumah" } }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.DEMO_MODE] = enabled }
    }

    suspend fun setUseHardwareVolumeForTvRemote(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.HARDWARE_VOLUME_TV] = enabled }
    }

    suspend fun setRequireBiometricForCctv(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.REQUIRE_BIOMETRIC_CCTV] = enabled }
    }

    suspend fun setBlockCctvScreenshots(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.BLOCK_CCTV_SCREENSHOTS] = enabled }
    }

    suspend fun setVoiceControlMode(mode: VoiceControlMode) {
        context.userPrefsDataStore.edit {
            it[Keys.VOICE_CONTROL_MODE] = mode.name
            if (mode == VoiceControlMode.MANUAL) {
                it[Keys.VOICE_PAUSED_UNTIL] = 0L
            }
        }
    }

    suspend fun setWakeWordAliases(aliases: List<String>) {
        val cleaned = aliases.map { WakeWordMatcher.normalize(it) }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { WakeWordMatcher.DEFAULT_ALIASES }
        context.userPrefsDataStore.edit {
            it[Keys.WAKE_WORD_ALIASES_JSON] = json.encodeToString(cleaned)
        }
    }

    suspend fun addWakeWordAlias(alias: String) {
        val norm = WakeWordMatcher.normalize(alias)
        if (norm.isBlank()) return
        context.userPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.WAKE_WORD_ALIASES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
            } ?: WakeWordMatcher.DEFAULT_ALIASES
            val updated = (current + norm).map { WakeWordMatcher.normalize(it) }
                .filter { it.isNotBlank() }
                .distinct()
            prefs[Keys.WAKE_WORD_ALIASES_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun setVoiceBeepEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.VOICE_BEEP_ENABLED] = enabled }
    }

    suspend fun setVoiceVibrateEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.VOICE_VIBRATE_ENABLED] = enabled }
    }

    suspend fun setVoiceTtsResponseEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.VOICE_TTS_RESPONSE] = enabled }
    }

    suspend fun setVoiceOnlyOnWifi(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.VOICE_ONLY_WIFI] = enabled }
    }

    suspend fun setVoiceOnlyWhileCharging(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.VOICE_ONLY_CHARGING] = enabled }
    }

    suspend fun setVoiceSchedule(enabled: Boolean, startMinutes: Int, endMinutes: Int) {
        context.userPrefsDataStore.edit {
            it[Keys.VOICE_SCHEDULE_ENABLED] = enabled
            it[Keys.VOICE_SCHEDULE_START_MIN] = startMinutes.coerceIn(0, 1439)
            it[Keys.VOICE_SCHEDULE_END_MIN] = endMinutes.coerceIn(0, 1439)
        }
    }

    suspend fun setVoicePausedUntilMillis(untilMillis: Long) {
        context.userPrefsDataStore.edit { it[Keys.VOICE_PAUSED_UNTIL] = untilMillis }
    }

    suspend fun updateVoiceServiceStatus(
        isRunning: Boolean,
        stateLabel: String,
        lastReason: String
    ) {
        context.userPrefsDataStore.edit {
            it[Keys.VOICE_SVC_RUNNING] = isRunning
            it[Keys.VOICE_SVC_STATE_LABEL] = stateLabel
            it[Keys.VOICE_SVC_LAST_REASON] = lastReason
            it[Keys.VOICE_SVC_UPDATED] = System.currentTimeMillis()
        }
    }
}
