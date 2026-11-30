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
 * Driver kerangka (stub) untuk kamera CCTV ONVIF dengan live view RTSP via Media3 RtspPlayerView.
 * TODO: Implementasikan WS-Discovery ONVIF (UDP 3702), GetStreamUri SOAP, dan simpan kredensial RTSP di CredentialStore.
 */
@Singleton
class OnvifCameraDriver @Inject constructor() : DeviceDriver {
    override val id: String = "onvif_camera"
    override val displayName: String = "Kamera CCTV ONVIF (RTSP)"
    override val description: String = "Segera hadir: deteksi kamera ONVIF lokal dan live stream RTSP lewat Media3."
    override val supportedTypes: Set<DeviceType> = setOf(DeviceType.CAMERA)
    override val isImplemented: Boolean = false

    override fun discover(): Flow<DiscoveredDevice> = emptyFlow()

    override suspend fun pair(d: DiscoveredDevice, input: PairingInput): Result<Device> =
        Result.failure(UnsupportedOperationException("Belum tersedia"))

    override suspend fun execute(device: Device, command: Command): Result<Unit> =
        Result.failure(UnsupportedOperationException("Belum tersedia"))

    override fun observeState(device: Device): Flow<DeviceState> = emptyFlow()

    override fun requiresSecurityConfirmation(command: Command): Boolean = false
}
