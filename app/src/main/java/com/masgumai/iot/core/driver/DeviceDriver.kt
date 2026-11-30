package com.masgumai.iot.core.driver

import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceState
import com.masgumai.iot.core.model.DeviceType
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
}
