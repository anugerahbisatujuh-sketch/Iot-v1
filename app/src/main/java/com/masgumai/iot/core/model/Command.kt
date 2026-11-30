package com.masgumai.iot.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
sealed class Command {
    @Serializable
    @SerialName("set_power")
    data class SetPower(val on: Boolean) : Command()

    @Serializable
    @SerialName("set_brightness")
    data class SetBrightness(val level: Int) : Command()

    @Serializable
    @SerialName("set_color_temp")
    data class SetColorTemp(val kelvin: Int) : Command()

    @Serializable
    @SerialName("set_color")
    data class SetColor(val rgbHex: String) : Command()

    @Serializable
    @SerialName("set_temperature")
    data class SetTemperature(val celsius: Int) : Command()

    @Serializable
    @SerialName("set_mode")
    data class SetMode(val mode: String) : Command()

    @Serializable
    @SerialName("set_fan_speed")
    data class SetFanSpeed(val speed: String) : Command()

    @Serializable
    @SerialName("volume_up")
    data object VolumeUp : Command()

    @Serializable
    @SerialName("volume_down")
    data object VolumeDown : Command()

    @Serializable
    @SerialName("set_volume")
    data class SetVolume(val level: Int) : Command()

    @Serializable
    @SerialName("set_mute")
    data class SetMute(val muted: Boolean) : Command()

    @Serializable
    @SerialName("set_input_source")
    data class SetInputSource(val source: String) : Command()

    @Serializable
    @SerialName("set_lock")
    data class SetLock(val locked: Boolean) : Command()

    @Serializable
    @SerialName("set_open_close")
    data class SetOpenClose(val open: Boolean) : Command()

    @Serializable
    @SerialName("set_position_percent")
    data class SetPositionPercent(val percent: Int) : Command()

    @Serializable
    @SerialName("start_stream")
    data object StartStream : Command()

    @Serializable
    @SerialName("stop_stream")
    data object StopStream : Command()

    @Serializable
    @SerialName("vacuum_start")
    data object VacuumStart : Command()

    @Serializable
    @SerialName("vacuum_pause")
    data object VacuumPause : Command()

    @Serializable
    @SerialName("vacuum_dock")
    data object VacuumDock : Command()

    @Serializable
    @SerialName("refresh_state")
    data object RefreshState : Command()

    fun describeId(): String = when (this) {
        is SetPower -> if (on) "Nyalakan" else "Matikan"
        is SetBrightness -> "Atur kecerahan ke $level%"
        is SetColorTemp -> "Atur suhu warna ke ${kelvin}K"
        is SetColor -> "Ubah warna ke $rgbHex"
        is SetTemperature -> "Atur suhu ke $celsius°C"
        is SetMode -> "Ubah mode ke $mode"
        is SetFanSpeed -> "Atur kecepatan kipas ke $speed"
        VolumeUp -> "Naikkan volume"
        VolumeDown -> "Turunkan volume"
        is SetVolume -> "Atur volume ke $level"
        is SetMute -> if (muted) "Bisukan suara" else "Aktifkan suara"
        is SetInputSource -> "Ganti input ke $source"
        is SetLock -> if (locked) "Kunci pintu" else "Buka kunci pintu"
        is SetOpenClose -> if (open) "Buka gerbang/penutup" else "Tutup gerbang/penutup"
        is SetPositionPercent -> "Atur posisi ke $percent%"
        StartStream -> "Mulai streaming video"
        StopStream -> "Hentikan streaming video"
        VacuumStart -> "Mulai membersihkan"
        VacuumPause -> "Jeda robot pembersih"
        VacuumDock -> "Kembalikan ke dock"
        RefreshState -> "Perbarui status"
    }
}
