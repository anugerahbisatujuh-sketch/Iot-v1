package com.masgumai.iot.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

enum class BiometricStatus(val labelId: String, val isUsable: Boolean) {
    AVAILABLE("Biometrik / PIN Perangkat Siap", true),
    NO_HARDWARE("Tidak Ada Sensor Biometrik", false),
    NONE_ENROLLED("Belum Ada Kunci Layar / Biometrik Terdaftar", false),
    UNAVAILABLE("Autentikasi Keamanan Tidak Tersedia", false)
}

@Singleton
class BiometricAuthManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val allowedAuthenticators =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun checkAvailability(): BiometricStatus {
        val manager = BiometricManager.from(context)
        return when (manager.canAuthenticate(allowedAuthenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricStatus.NO_HARDWARE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NONE_ENROLLED
            else -> BiometricStatus.UNAVAILABLE
        }
    }

    suspend fun authenticate(
        activity: FragmentActivity,
        title: String = "Verifikasi Keamanan",
        subtitle: String = "Konfirmasi dengan sidik jari, wajah, atau PIN perangkat"
    ): Result<Unit> = suspendCancellableCoroutine { continuation ->
        val status = checkAvailability()
        if (!status.isUsable) {
            continuation.resume(Result.failure(IllegalStateException(status.labelId)))
            return@suspendCancellableCoroutine
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (continuation.isActive) {
                    continuation.resume(Result.success(Unit))
                }
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (continuation.isActive) {
                    continuation.resume(Result.failure(SecurityException(errString.toString())))
                }
            }

            override fun onAuthenticationFailed() {
                // Pengguna masih bisa mencoba ulang di dialog sistem; jangan selesaikan coroutine dulu.
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(allowedAuthenticators)
            .setConfirmationRequired(true)
            .build()

        activity.runOnUiThread {
            runCatching {
                prompt.authenticate(promptInfo)
            }.onFailure { err ->
                if (continuation.isActive) {
                    continuation.resume(Result.failure(err))
                }
            }
        }
    }
}
