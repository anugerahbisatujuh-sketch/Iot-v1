package com.masgumai.iot.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Penyimpanan kredensial terenkripsi berbasis EncryptedSharedPreferences + Android Keystore.
 * Menyimpan client-key TV, AES key perangkat AC, token, dan password kamera secara aman.
 */
@Singleton
class CredentialStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private companion object {
        const val PREFS_NAME = "masgumai_iot_secure_credentials"
    }

    private val prefs: SharedPreferences by lazy { createEncryptedPrefs() }

    private fun createEncryptedPrefs(): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            // Jika Keystore korup setelah restore/ganti kunci sistem, bersihkan file dan buat ulang
            runCatching { context.deleteSharedPreferences(PREFS_NAME) }
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }

    fun saveSecret(deviceId: String, key: String, value: String) {
        prefs.edit().putString(composeKey(deviceId, key), value).apply()
    }

    fun getSecret(deviceId: String, key: String): String? {
        return prefs.getString(composeKey(deviceId, key), null)
    }

    fun removeSecret(deviceId: String, key: String) {
        prefs.edit().remove(composeKey(deviceId, key)).apply()
    }

    fun removeDeviceSecrets(deviceId: String) {
        val prefix = "${deviceId}::"
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    fun storedKeyCount(): Int = prefs.all.size

    fun isEncryptedStorageReady(): Boolean = runCatching {
        prefs.contains("__probe__")
        true
    }.getOrDefault(false)

    private fun composeKey(deviceId: String, key: String): String = "${deviceId}::${key}"
}
