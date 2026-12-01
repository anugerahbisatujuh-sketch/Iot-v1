package com.masgumai.iot.di

import com.masgumai.iot.core.driver.DeviceDriver
import com.masgumai.iot.drivers.gree.GreeDriver
import com.masgumai.iot.drivers.gree.GreeProtocol
import com.masgumai.iot.drivers.gree.GreeProtocolV1
import com.masgumai.iot.drivers.lgwebos.LgWebOsDriver
import com.masgumai.iot.drivers.stubs.GenericHttpDriver
import com.masgumai.iot.drivers.stubs.MqttBridgeDriver
import com.masgumai.iot.drivers.onvif.OnvifCameraDriver
import com.masgumai.iot.drivers.stubs.SmartGateDriver
import com.masgumai.iot.drivers.stubs.SmartLockDriver
import com.masgumai.iot.drivers.stubs.TuyaLocalDriver
import com.masgumai.iot.drivers.stubs.VacuumDriver
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * Registrasi semua driver perangkat melalui Hilt Multibinding (@IntoSet).
 * Untuk menambah driver baru: buat 1 kelas implementasi DeviceDriver, lalu tambahkan 1 baris @Binds @IntoSet di sini.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class DriverModule {

    @Binds
    abstract fun bindGreeProtocol(impl: GreeProtocolV1): GreeProtocol

    @Binds
    @IntoSet
    abstract fun bindGreeDriver(impl: GreeDriver): DeviceDriver

    @Binds
    @IntoSet
    abstract fun bindLgWebOsDriver(impl: LgWebOsDriver): DeviceDriver

    @Binds
    @IntoSet
    abstract fun bindGenericHttpDriver(impl: GenericHttpDriver): DeviceDriver

    @Binds
    @IntoSet
    abstract fun bindMqttBridgeDriver(impl: MqttBridgeDriver): DeviceDriver

    @Binds
    @IntoSet
    abstract fun bindOnvifCameraDriver(impl: OnvifCameraDriver): DeviceDriver

    @Binds
    @IntoSet
    abstract fun bindTuyaLocalDriver(impl: TuyaLocalDriver): DeviceDriver

    @Binds
    @IntoSet
    abstract fun bindSmartGateDriver(impl: SmartGateDriver): DeviceDriver

    @Binds
    @IntoSet
    abstract fun bindSmartLockDriver(impl: SmartLockDriver): DeviceDriver

    @Binds
    @IntoSet
    abstract fun bindVacuumDriver(impl: VacuumDriver): DeviceDriver
}
