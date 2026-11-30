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
 * Driver kerangka (stub) untuk bridge MQTT lokal (Home Assistant / Zigbee2MQTT).
 * TODO: Implementasikan MqttTransport dan auto-discovery topik zigbee2mqtt/bridge/devices.
 */
@Singleton
class MqttBridgeDriver @Inject constructor() : DeviceDriver {
    override val id: String = "mqtt_bridge"
    override val displayName: String = "MQTT Bridge (Home Assistant / Zigbee2MQTT)"
    override val description: String = "Segera hadir: integrasi broker MQTT lokal untuk Zigbee2MQTT dan Home Assistant."
    override val supportedTypes: Set<DeviceType> = setOf(
        DeviceType.LIGHT,
        DeviceType.SWITCH,
        DeviceType.SENSOR,
        DeviceType.FAN,
        DeviceType.CUSTOM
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
