package com.masgumai.iot.core.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.masgumai.iot.security.BiometricAuthManager
import com.masgumai.iot.security.BiometricStatus
import com.masgumai.iot.security.CredentialStore
import com.masgumai.iot.transport.IrTransport
import com.masgumai.iot.voice.OnDeviceSpeechSupport
import com.masgumai.iot.voice.SpeechRecognitionManager
import com.masgumai.iot.voice.SpeechRecognizerWakeEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.runBlocking
import java.net.Inet4Address
import java.net.NetworkInterface
import javax.inject.Inject
import javax.inject.Singleton

data class CapabilityItemStatus(
    val id: String,
    val title: String,
    val valueText: String,
    val explanation: String,
    val isSupported: Boolean,
    val isOptional: Boolean = false
)

data class PhoneCapabilitiesSnapshot(
    val androidVersionLabel: String,
    val isWifiConnected: Boolean,
    val localIpAddress: String?,
    val hasMicrophoneHardware: Boolean,
    val hasRecordAudioPermission: Boolean,
    val isSpeechRecognizerAvailable: Boolean,
    val onDeviceSpeechSupport: OnDeviceSpeechSupport = OnDeviceSpeechSupport(
        supported = false,
        needsIndonesianPackDownload = false,
        reason = "Belum diperiksa"
    ),
    val hasIrEmitter: Boolean,
    val biometricStatus: BiometricStatus,
    val isEncryptedStoreReady: Boolean,
    val items: List<CapabilityItemStatus>
)

@Singleton
class DeviceCapabilitiesInspector @Inject constructor(
    @ApplicationContext private val context: Context,
    private val irTransport: IrTransport,
    private val speechRecognitionManager: SpeechRecognitionManager,
    private val speechRecognizerWakeEngine: SpeechRecognizerWakeEngine,
    private val biometricAuthManager: BiometricAuthManager,
    private val credentialStore: CredentialStore
) {
    fun inspect(): PhoneCapabilitiesSnapshot {
        val sdkInt = Build.VERSION.SDK_INT
        val release = Build.VERSION.RELEASE
        val androidLabel = "Android $release (API $sdkInt)"

        val wifiInfo = inspectWifiState()
        val hasMicHw = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
        val hasMicPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val speechReady = speechRecognitionManager.isAvailable()
        val onDeviceSupport = runCatching {
            runBlocking { speechRecognizerWakeEngine.checkOnDeviceIndonesianSupport() }
        }.getOrElse {
            val avail = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
            OnDeviceSpeechSupport(
                supported = avail,
                needsIndonesianPackDownload = !avail && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                reason = if (avail) "Siap (on-device)" else "Perlu Android 12+ & paket suara offline Indonesia"
            )
        }
        val irSupported = irTransport.hasIrEmitter()
        val bioStatus = biometricAuthManager.checkAvailability()
        val keystoreReady = credentialStore.isEncryptedStorageReady()

        val items = listOf(
            CapabilityItemStatus(
                id = "android_os",
                title = "Versi Sistem Android",
                valueText = androidLabel,
                explanation = "Memenuhi syarat minimum Android 8.0 (API 26) tanpa Google Play Services.",
                isSupported = sdkInt >= Build.VERSION_CODES.O
            ),
            CapabilityItemStatus(
                id = "wifi",
                title = "Koneksi WiFi Lokal",
                valueText = if (wifiInfo.first) {
                    "Terhubung (${wifiInfo.second ?: "IP lokal aktif"})"
                } else {
                    "Tidak terhubung ke WiFi"
                },
                explanation = if (wifiInfo.first) {
                    "Siap memindai dan mengontrol perangkat IoT di jaringan LAN yang sama."
                } else {
                    "Hubungkan HP ke jaringan WiFi lokal yang sama dengan perangkat pintar Anda."
                },
                isSupported = wifiInfo.first
            ),
            CapabilityItemStatus(
                id = "microphone",
                title = "Mikrofon & Izin Rekam Audio",
                valueText = when {
                    !hasMicHw -> "Perangkat keras mikrofon tidak tersedia"
                    hasMicPerm -> "Siap (Izin diberikan)"
                    else -> "Belum diizinkan"
                },
                explanation = when {
                    !hasMicHw -> "Fitur kontrol suara dinonaktifkan; seluruh tombol kontrol layar tetap berfungsi penuh."
                    hasMicPerm -> "Mikrofon siap mendengarkan perintah suara."
                    else -> "Diperlukan izin RECORD_AUDIO agar tombol mikrofon dapat menerima perintah suara."
                },
                isSupported = hasMicHw && hasMicPerm,
                isOptional = true
            ),
            CapabilityItemStatus(
                id = "speech",
                title = "SpeechRecognizer (id-ID)",
                valueText = if (speechReady) "Tersedia (Bawaan Android)" else "Tidak tersedia di perangkat ini",
                explanation = if (speechReady) {
                    "Pengenalan suara Bahasa Indonesia bawaan sistem aktif untuk Mode Manual."
                } else {
                    "Layanan pengenalan suara sistem tidak terpasang; kontrol tombol manual tetap berfungsi penuh."
                },
                isSupported = speechReady,
                isOptional = true
            ),
            CapabilityItemStatus(
                id = "speech_on_device",
                title = "Suara offline (on-device)",
                valueText = if (onDeviceSupport.supported) {
                    "Siap (On-Device id-ID)"
                } else {
                    "Belum siap untuk Mode 24 Jam"
                },
                explanation = onDeviceSupport.reason,
                isSupported = onDeviceSupport.supported,
                isOptional = true
            ),
            CapabilityItemStatus(
                id = "biometric",
                title = "Keamanan Biometrik / PIN Perangkat",
                valueText = bioStatus.labelId,
                explanation = if (bioStatus.isUsable) {
                    "Digunakan untuk mengonfirmasi perintah sensitif seperti membuka gerbang atau kunci pintu."
                } else {
                    "Aktifkan kunci layar/sidik jari di pengaturan HP agar perintah gerbang & kunci pintu dapat diverifikasi."
                },
                isSupported = bioStatus.isUsable,
                isOptional = true
            ),
            CapabilityItemStatus(
                id = "ir",
                title = "Pemancar Inframerah (IR Blaster)",
                valueText = if (irSupported) "Tersedia" else "Tidak tersedia di HP ini",
                explanation = if (irSupported) {
                    "Hardware IR terdeteksi dan siap dipakai driver IR lokal."
                } else {
                    "Opsional: HP ini tidak memiliki pemancar IR. Kontrol WiFi tetap berjalan normal tanpa gangguan."
                },
                isSupported = irSupported,
                isOptional = true
            ),
            CapabilityItemStatus(
                id = "keystore",
                title = "Penyimpanan Kredensial Terenkripsi",
                valueText = if (keystoreReady) "Aktif (Keystore AES-256)" else "Terbatas",
                explanation = "Client-key TV, kunci AES AC, dan token perangkat dienkripsi aman di Android Keystore.",
                isSupported = keystoreReady
            )
        )

        return PhoneCapabilitiesSnapshot(
            androidVersionLabel = androidLabel,
            isWifiConnected = wifiInfo.first,
            localIpAddress = wifiInfo.second,
            hasMicrophoneHardware = hasMicHw,
            hasRecordAudioPermission = hasMicPerm,
            isSpeechRecognizerAvailable = speechReady,
            onDeviceSpeechSupport = onDeviceSupport,
            hasIrEmitter = irSupported,
            biometricStatus = bioStatus,
            isEncryptedStoreReady = keystoreReady,
            items = items
        )
    }

    private fun inspectWifiState(): Pair<Boolean, String?> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val localIp = findLocalIpv4Address()
        return isWifi to localIp
    }

    private fun findLocalIpv4Address(): String? {
        return runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList()
                ?.filter { it.isUp && !it.isLoopback }
                ?.flatMap { it.inetAddresses.toList() }
                ?.filterIsInstance<Inet4Address>()
                ?.firstOrNull { it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()
    }
}
