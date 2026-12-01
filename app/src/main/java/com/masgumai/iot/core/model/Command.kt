package com.masgumai.iot.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class RemoteKey(val labelId: String) {
    UP("Atas"),
    DOWN("Bawah"),
    LEFT("Kiri"),
    RIGHT("Kanan"),
    ENTER("OK"),
    BACK("Kembali"),
    HOME("Beranda TV"),
    MENU("Menu"),
    EXIT("Keluar"),
    INFO("Info"),
    RED("Merah"),
    GREEN("Hijau"),
    YELLOW("Kuning"),
    BLUE("Biru"),
    NUM_0("0"),
    NUM_1("1"),
    NUM_2("2"),
    NUM_3("3"),
    NUM_4("4"),
    NUM_5("5"),
    NUM_6("6"),
    NUM_7("7"),
    NUM_8("8"),
    NUM_9("9"),
    ASTERISK("*"),
    DASH("-"),
    LIST("Daftar Channel"),
    CHANNEL_UP("Channel +"),
    CHANNEL_DOWN("Channel -"),
    VOLUME_UP("Volume +"),
    VOLUME_DOWN("Volume -"),
    MUTE("Bisukan"),
    PLAY("Putar"),
    PAUSE("Jeda"),
    STOP("Berhenti"),
    REWIND("Mundur"),
    FASTFORWARD("Maju")
}

@Serializable
enum class MediaAction(val labelId: String) {
    PLAY("Putar"),
    PAUSE("Jeda"),
    STOP("Berhenti"),
    REWIND("Mundur Cepat"),
    FASTFORWARD("Maju Cepat")
}

@Serializable
data class TvApp(
    val id: String,
    val title: String,
    val iconUrl: String? = null
)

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

    @Serializable
    @SerialName("send_key")
    data class SendKey(val key: RemoteKey) : Command()

    @Serializable
    @SerialName("pointer_move")
    data class PointerMove(val dx: Int, val dy: Int) : Command()

    @Serializable
    @SerialName("pointer_click")
    data object PointerClick : Command()

    @Serializable
    @SerialName("pointer_scroll")
    data class PointerScroll(val dx: Int, val dy: Int) : Command()

    @Serializable
    @SerialName("launch_app")
    data class LaunchApp(
        val appId: String,
        val appName: String? = null
    ) : Command()

    @Serializable
    @SerialName("send_text")
    data class SendText(val text: String) : Command()

    @Serializable
    @SerialName("delete_text")
    data class DeleteText(val count: Int = 1) : Command()

    @Serializable
    @SerialName("send_enter")
    data object SendEnter : Command()

    @Serializable
    @SerialName("channel_up")
    data object ChannelUp : Command()

    @Serializable
    @SerialName("channel_down")
    data object ChannelDown : Command()

    @Serializable
    @SerialName("media")
    data class Media(val action: MediaAction) : Command()

    @Serializable
    @SerialName("set_display_light")
    data class SetDisplayLight(val on: Boolean) : Command()

    @Serializable
    @SerialName("set_turbo")
    data class SetTurbo(val on: Boolean) : Command()

    @Serializable
    @SerialName("set_quiet")
    data class SetQuiet(val on: Boolean) : Command()

    @Serializable
    @SerialName("set_vertical_swing")
    data class SetVerticalSwing(val mode: String) : Command()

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
        is SendKey -> "Tombol ${key.labelId}"
        is PointerMove -> "Gerakkan kursor ($dx, $dy)"
        PointerClick -> "Klik kursor TV"
        is PointerScroll -> "Gulir kursor ($dx, $dy)"
        is LaunchApp -> "Buka aplikasi ${appName ?: appId}"
        is SendText -> "Kirim teks \"$text\""
        is DeleteText -> "Hapus $count karakter"
        SendEnter -> "Tekan Enter keyboard TV"
        ChannelUp -> "Channel berikutnya"
        ChannelDown -> "Channel sebelumnya"
        is Media -> "Media: ${action.labelId}"
        is SetDisplayLight -> if (on) "Nyalakan lampu display AC" else "Matikan lampu display AC"
        is SetTurbo -> if (on) "Aktifkan mode Turbo AC" else "Matikan mode Turbo AC"
        is SetQuiet -> if (on) "Aktifkan mode Senyap AC" else "Matikan mode Senyap AC"
        is SetVerticalSwing -> "Atur swing atas-bawah ke $mode"
    }
}
