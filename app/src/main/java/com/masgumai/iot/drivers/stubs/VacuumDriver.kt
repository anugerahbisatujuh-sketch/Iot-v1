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
 * Driver kerangka (stub) untuk robot pembersih lokal (Valetudo / miIO LAN).
 * TODO: Implementasikan UDP miIO/Valetudo REST API untuk start, pause, dan return-to-dock.
 */
@Singleton
class VacuumDriver @Inject constructor() : DeviceDriver {
    override val id: String = "robot_vacuum"
    override val displayName: String = "Robot Pembersih (Vacuum LAN)"
    override val description: String = "Segera hadir: kontrol mulai, jeda, dan kembali ke dock untuk robot pembersih WiFi."
    override val supportedTypes: Set<DeviceType> = setOf(DeviceType.VACUUM)
    override val isImplemented: Boolean = false

    override fun discover(): Flow<DiscoveredDevice> = emptyFlow()

    override suspend fun pair(d: DiscoveredDevice, input: PairingInput): Result<Device> =
        Result.failure(UnsupportedOperationException("Belum tersedia"))

    override suspend fun execute(device: Device, command: Command): Result<Unit> =
        Result.failure(UnsupportedOperationException("Belum tersedia"))

    override fun observeState(device: Device): Flow<DeviceState> = emptyFlow()

    override fun requiresSecurityConfirmation(command: Command): Boolean = false
}
