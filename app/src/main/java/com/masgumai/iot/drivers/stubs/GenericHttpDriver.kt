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
 * Driver kerangka (stub) untuk lampu/saklar REST lokal seperti Shelly atau Tasmota.
 * TODO: Implementasikan mDNS discovery + endpoint HTTP /rpc/Switch.Set (Shelly) & /cm?cmnd=Power (Tasmota).
 */
@Singleton
class GenericHttpDriver @Inject constructor() : DeviceDriver {
    override val id: String = "generic_http"
    override val displayName: String = "Lampu / Saklar HTTP (Shelly / Tasmota)"
    override val description: String = "Segera hadir: kontrol perangkat REST lokal seperti Shelly Gen1/Gen2 dan Tasmota."
    override val supportedTypes: Set<DeviceType> = setOf(DeviceType.LIGHT, DeviceType.SWITCH, DeviceType.FAN)
    override val isImplemented: Boolean = false

    override fun discover(): Flow<DiscoveredDevice> = emptyFlow()

    override suspend fun pair(d: DiscoveredDevice, input: PairingInput): Result<Device> =
        Result.failure(UnsupportedOperationException("Belum tersedia"))

    override suspend fun execute(device: Device, command: Command): Result<Unit> =
        Result.failure(UnsupportedOperationException("Belum tersedia"))

    override fun observeState(device: Device): Flow<DeviceState> = emptyFlow()

    override fun requiresSecurityConfirmation(command: Command): Boolean = false
}
