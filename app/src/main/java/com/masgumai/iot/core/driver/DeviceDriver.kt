package com.masgumai.iot.core.driver

import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceState
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.core.model.TvApp
import kotlinx.coroutines.flow.Flow

interface DeviceDriver {
    val id: String
    val displayName: String
    val description: String
    val supportedTypes: Set<DeviceType>

    /**
     * True jika driver sudah diimplementasikan penuh.
     * False untuk driver kerangka (stub) agar UI menampilkan status "Segera hadir" / "Belum tersedia".
     */
    val isImplemented: Boolean get() = true

    /**
     * Petunjuk opsional yang ditampilkan kepada pengguna saat proses pairing/penambahan perangkat.
     */
    val pairingHint: String? get() = null

    fun discover(): Flow<DiscoveredDevice>

    suspend fun pair(d: DiscoveredDevice, input: PairingInput): Result<Device>

    suspend fun execute(device: Device, command: Command): Result<Unit>

    fun observeState(device: Device): Flow<DeviceState>

    fun requiresSecurityConfirmation(command: Command): Boolean

    fun manualConnectFields(): List<PairingField> = emptyList()

    /**
     * Dipanggil saat perangkat tersimpan terhubung kembali agar driver dapat menambahkan
     * capability baru secara otomatis (backward-compatible) tanpa menghapus data lama.
     */
    fun expectedCapabilities(existing: Device): List<Capability>? = null
}

sealed class RemoteSessionStatus {
    data object Idle : RemoteSessionStatus()
    data object Connecting : RemoteSessionStatus()
    data class Connected(
        val hasPointerSocket: Boolean = false,
        val activeAddress: String? = null
    ) : RemoteSessionStatus()
    data class Reconnecting(val attempt: Int, val reason: String? = null) : RemoteSessionStatus()
    data class Error(
        val message: String,
        val requiresRePairing: Boolean = false
    ) : RemoteSessionStatus()
}

/**
 * Antarmuka opsional bagi driver TV/media yang mendukung sesi WebSocket persisten
 * selama layar Remote terbuka (tanpa register ulang setiap tombol).
 */
interface PersistentRemoteDriver {
    fun observeRemoteSession(deviceId: String): Flow<RemoteSessionStatus>
    suspend fun openRemoteSession(device: Device)
    suspend fun closeRemoteSession(deviceId: String)
    suspend fun fetchInstalledApps(device: Device): Result<List<TvApp>>
    suspend fun rePairRemote(device: Device): Result<Unit>
}
