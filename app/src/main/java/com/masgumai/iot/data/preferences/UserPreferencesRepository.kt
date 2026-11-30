package com.masgumai.iot.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "masgumai_iot_prefs")

enum class ThemeMode(val labelId: String) {
    SYSTEM("Ikuti Sistem"),
    DARK("Mode Gelap"),
    LIGHT("Mode Terang")
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val useDynamicColor: Boolean = false,
    val voiceFeedbackEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val capabilitiesChecked: Boolean = false,
    val localNickname: String = "Penghuni Rumah",
    val isDemoMode: Boolean = false
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val VOICE_FEEDBACK = booleanPreferencesKey("voice_feedback")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val CAPABILITIES_CHECKED = booleanPreferencesKey("capabilities_checked")
        val LOCAL_NICKNAME = stringPreferencesKey("local_nickname")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
    }

    val preferences: Flow<UserPreferences> = context.userPrefsDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name
        val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.LIGHT)
        UserPreferences(
            themeMode = themeMode,
            useDynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            voiceFeedbackEnabled = prefs[Keys.VOICE_FEEDBACK] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            capabilitiesChecked = prefs[Keys.CAPABILITIES_CHECKED] ?: false,
            localNickname = prefs[Keys.LOCAL_NICKNAME]?.takeIf { it.isNotBlank() } ?: "Penghuni Rumah",
            isDemoMode = prefs[Keys.DEMO_MODE] ?: false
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
}
