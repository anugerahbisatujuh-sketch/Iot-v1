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
 * Driver kerangka (stub) untuk protokol Tuya Local (UDP broadcast 6666/6667 + TCP 6668).
 * TODO: Implementasikan handshake protokol Tuya v3.3/v3.4/v3.5 dengan localKey tersimpan di CredentialStore.
 */
@Singleton
class TuyaLocalDriver @Inject constructor() : DeviceDriver {
    override val id: String = "tuya_local"
    override val displayName: String = "Tuya Local (Lampu, Saklar, Stopkontak)"
    override val description: String = "Segera hadir: kontrol perangkat Tuya/Smart Life secara lokal tanpa cloud."
    override val supportedTypes: Set<DeviceType> = setOf(
        DeviceType.LIGHT,
        DeviceType.SWITCH,
        DeviceType.FAN,
        DeviceType.SENSOR
    )
    override val isImplemented: Boolean = false

    override fun discover(): Flow<DiscoveredDevice> = emptyFlow()

    override suspend fun pair(d: DiscoveredDevice, input: PairingInput): Result<Device> =
        Result.failure(UnsupportedOperationException("Belum tersedia"))

    override suspend fun execute(device: Device, command: Command): Result<Unit> =
        Result.failure(UnsupportedOperationException("Belum tersedia"))

    override fun observeState(device: Device): Flow<DeviceState> = emptyFlow()

    override fun requiresSecurityConfirmation(command: Command): Boolean = false
}
