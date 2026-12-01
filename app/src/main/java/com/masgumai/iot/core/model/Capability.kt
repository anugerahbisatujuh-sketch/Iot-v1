package com.masgumai.iot.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
sealed class Capability {
    @Serializable
    @SerialName("on_off")
    data object OnOff : Capability()

    @Serializable
    @SerialName("dimmer")
    data class Dimmer(
        val min: Int = 0,
        val max: Int = 100
    ) : Capability()

    @Serializable
    @SerialName("color_temp")
    data class ColorTemp(
        val minKelvin: Int = 2700,
        val maxKelvin: Int = 6500
    ) : Capability()

    @Serializable
    @SerialName("color")
    data object Color : Capability()

    @Serializable
    @SerialName("temperature")
    data class Temperature(
        val min: Int = 16,
        val max: Int = 30,
        val step: Int = 1
    ) : Capability()

    @Serializable
    @SerialName("mode")
    data class Mode(
        val options: List<String>
    ) : Capability()

    @Serializable
    @SerialName("fan_speed")
    data class FanSpeed(
        val options: List<String>
    ) : Capability()

    @Serializable
    @SerialName("volume")
    data object Volume : Capability()

    @Serializable
    @SerialName("input_source")
    data class InputSource(
        val options: List<String>
    ) : Capability()

    @Serializable
    @SerialName("lock_unlock")
    data object LockUnlock : Capability()

    @Serializable
    @SerialName("open_close")
    data object OpenClose : Capability()

    @Serializable
    @SerialName("position_percent")
    data object PositionPercent : Capability()

    @Serializable
    @SerialName("video_stream")
    data class VideoStream(
        val url: String
    ) : Capability()

    @Serializable
    @SerialName("vacuum_control")
    data class VacuumControl(
        val start: Boolean = true,
        val pause: Boolean = true,
        val dock: Boolean = true
    ) : Capability()

    @Serializable
    @SerialName("sensor_reading")
    data class SensorReading(
        val unit: String,
        val label: String = "Pembacaan"
    ) : Capability()

    @Serializable
    @SerialName("remote_keys")
    data object RemoteKeys : Capability()

    @Serializable
    @SerialName("touchpad")
    data object Touchpad : Capability()

    @Serializable
    @SerialName("app_launcher")
    data object AppLauncher : Capability()

    @Serializable
    @SerialName("text_input")
    data object TextInput : Capability()

    @Serializable
    @SerialName("channel_control")
    data object ChannelControl : Capability()

    @Serializable
    @SerialName("media_control")
    data object MediaControl : Capability()

    @Serializable
    @SerialName("display_light")
    data object DisplayLight : Capability()

    @Serializable
    @SerialName("turbo_mode")
    data object TurboMode : Capability()

    @Serializable
    @SerialName("quiet_mode")
    data object QuietMode : Capability()

    @Serializable
    @SerialName("vertical_swing")
    data class VerticalSwing(
        val options: List<String> = listOf(
            "Mati",
            "Penuh",
            "Atas",
            "Tengah-Atas",
            "Tengah",
            "Tengah-Bawah",
            "Bawah"
        )
    ) : Capability()
}
