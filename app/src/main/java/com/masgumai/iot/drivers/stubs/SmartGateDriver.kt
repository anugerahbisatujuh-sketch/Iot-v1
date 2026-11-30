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
 * Driver kerangka (stub) untuk penggerak gerbang pintar lokal.
 * TODO: Implementasikan kontrol HTTP/MQTT lokal untuk relai gerbang dan sensor batas buka/tutup.
 */
@Singleton
class SmartGateDriver @Inject constructor() : DeviceDriver {
    override val id: String = "smart_gate"
    override val displayName: String = "Gerbang Pintar (Smart Gate)"
    override val description: String = "Segera hadir: kontrol buka/tutup gerbang dengan proteksi biometrik."
    override val supportedTypes: Set<DeviceType> = setOf(DeviceType.GATE)
    override val isImplemented: Boolean = false

    override fun discover(): Flow<DiscoveredDevice> = emptyFlow()

    override suspend fun pair(d: DiscoveredDevice, input: PairingInput): Result<Device> =
        Result.failure(UnsupportedOperationException("Belum tersedia"))

    override suspend fun execute(device: Device, command: Command): Result<Unit> =
        Result.failure(UnsupportedOperationException("Belum tersedia"))

    override fun observeState(device: Device): Flow<DeviceState> = emptyFlow()

    override fun requiresSecurityConfirmation(command: Command): Boolean =
        when (command) {
            is Command.SetOpenClose -> command.open
            is Command.SetPositionPercent -> command.percent > 0
            else -> false
        }
}
