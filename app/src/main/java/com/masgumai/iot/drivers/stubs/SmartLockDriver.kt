package com.masgumai.iot.drivers.stubs

import com.masgumai.iot.core.driver.DeviceDriver
import com.masgumai.iot.core.driver.DiscoveredDevice
import com.masgumai.iot.core.driver.PairingInput
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceState
import com.masgumai.iot.core.model.DeviceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Driver kerangka (stub) untuk kunci pintu pintar lokal.
 * TODO: Implementasikan protokol jembatan WiFi lokal untuk lock/unlock dan status baterai.
 */
@Singleton
class SmartLockDriver @Inject constructor() : DeviceDriver {
    override val id: String = "smart_lock"
    override val displayName: String = "Kunci Pintu Pintar (Smart Lock)"
    override val description: String = "Segera hadir: kontrol kunci pintu lokal dengan verifikasi biometrik/PIN wajib."
    override val supportedTypes: Set<DeviceType> = setOf(DeviceType.DOOR_LOCK)
    override val isImplemented: Boolean = false

    override fun discover(): Flow<DiscoveredDevice> = emptyFlow()

    override suspend fun pair(d: DiscoveredDevice, input: PairingInput): Result<Device> =
        Result.failure(UnsupportedOperationException("Belum tersedia"))

    override suspend fun execute(device: Device, command: Command): Result<Unit> =
        Result.failure(UnsupportedOperationException("Belum tersedia"))

    override fun observeState(device: Device): Flow<DeviceState> = emptyFlow()

    override fun requiresSecurityConfirmation(command: Command): Boolean =
        command is Command.SetLock && !command.locked
}
