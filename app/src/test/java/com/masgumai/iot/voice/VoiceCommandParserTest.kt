package com.masgumai.iot.voice

import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.core.model.Room
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VoiceCommandParserTest {

    private lateinit var parser: VoiceCommandParser

    private val roomLiving = Room(id = "r_living", name = "Ruang Tamu")
    private val roomBedroom = Room(id = "r_bed", name = "Kamar")

    private val acKamar = Device(
        id = "dev_ac_1",
        name = "AC Kamar",
        type = DeviceType.AC,
        driverId = "gree_ac",
        roomId = "r_bed",
        address = "192.168.1.20",
        capabilities = listOf(
            Capability.OnOff,
            Capability.Temperature(min = 16, max = 30, step = 1),
            Capability.Mode(options = listOf("Auto", "Cool", "Dry", "Fan", "Heat")),
            Capability.FanSpeed(options = listOf("Auto", "Low", "Medium", "High"))
        ),
        aliases = listOf("pendingin tidur")
    )

    private val tvRuangTamu = Device(
        id = "dev_tv_1",
        name = "TV Ruang Tamu",
        type = DeviceType.TV,
        driverId = "lg_webos",
        roomId = "r_living",
        address = "192.168.1.30",
        capabilities = listOf(
            Capability.OnOff,
            Capability.Volume,
            Capability.InputSource(options = listOf("HDMI_1", "HDMI_2", "AV_1")),
            Capability.RemoteKeys,
            Capability.Touchpad,
            Capability.AppLauncher,
            Capability.TextInput,
            Capability.ChannelControl,
            Capability.MediaControl
        ),
        aliases = listOf("televisi utama")
    )

    private val lampuTeras = Device(
        id = "dev_lamp_1",
        name = "Lampu Teras",
        type = DeviceType.LIGHT,
        driverId = "generic_http",
        roomId = null,
        address = "192.168.1.40",
        capabilities = listOf(Capability.OnOff, Capability.Dimmer(0, 100))
    )

    private val gerbangDepan = Device(
        id = "dev_gate_1",
        name = "Gerbang Depan",
        type = DeviceType.GATE,
        driverId = "smart_gate",
        roomId = null,
        address = "192.168.1.50",
        capabilities = listOf(Capability.OpenClose)
    )

    private val pintuUtama = Device(
        id = "dev_lock_1",
        name = "Pintu Utama",
        type = DeviceType.DOOR_LOCK,
        driverId = "smart_lock",
        roomId = null,
        address = "192.168.1.51",
        capabilities = listOf(Capability.LockUnlock)
    )

    private val allDevices = listOf(acKamar, tvRuangTamu, lampuTeras, gerbangDepan, pintuUtama)
    private val allRooms = listOf(roomLiving, roomBedroom)

    @Before
    fun setup() {
        parser = VoiceCommandParser()
    }

    @Test
    fun `nyalakan AC kamar parses to SetPower true`() {
        val result = parser.parse("nyalakan AC kamar", allDevices, allRooms)
        assertTrue(result is VoiceParseResult.Matched)
        val matched = result as VoiceParseResult.Matched
        assertEquals(acKamar.id, matched.device.id)
        assertEquals(Command.SetPower(true), matched.command)
    }

    @Test
    fun `matikan TV ruang tamu parses to SetPower false`() {
        val result = parser.parse("matikan TV ruang tamu", allDevices, allRooms)
        assertTrue(result is VoiceParseResult.Matched)
        val matched = result as VoiceParseResult.Matched
        assertEquals(tvRuangTamu.id, matched.device.id)
        assertEquals(Command.SetPower(false), matched.command)
    }

    @Test
    fun `AC kamar suhu 24 parses to SetTemperature 24`() {
        val result = parser.parse("AC kamar suhu 24", allDevices, allRooms)
        assertTrue(result is VoiceParseResult.Matched)
        val matched = result as VoiceParseResult.Matched
        assertEquals(acKamar.id, matched.device.id)
        assertEquals(Command.SetTemperature(24), matched.command)
    }

    @Test
    fun `mode dingin and kipas kencang map to AC options`() {
        val modeRes = parser.parse("AC kamar mode dingin", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(Command.SetMode("Cool"), modeRes.command)

        val fanRes = parser.parse("AC kamar kipas kencang", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(Command.SetFanSpeed("High"), fanRes.command)
    }

    @Test
    fun `TV volume and input commands parse accurately`() {
        val upRes = parser.parse("naikkan volume TV ruang tamu", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(Command.VolumeUp, upRes.command)

        val muteRes = parser.parse("bisukan televisi utama", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(tvRuangTamu.id, muteRes.device.id)
        assertEquals(Command.SetMute(true), muteRes.command)

        val hdmiRes = parser.parse("TV ruang tamu ganti ke HDMI 2", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(Command.SetInputSource("HDMI_2"), hdmiRes.command)
    }

    @Test
    fun `alias matching works without hardcoded brand`() {
        val result = parser.parse("matikan pendingin tidur", allDevices, allRooms)
        assertTrue(result is VoiceParseResult.Matched)
        val matched = result as VoiceParseResult.Matched
        assertEquals(acKamar.id, matched.device.id)
        assertEquals(Command.SetPower(false), matched.command)
    }

    @Test
    fun `dimmer and security commands parse accurately`() {
        val dimRes = parser.parse("atur kecerahan lampu teras 60 persen", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(lampuTeras.id, dimRes.device.id)
        assertEquals(Command.SetBrightness(60), dimRes.command)

        val gateRes = parser.parse("buka gerbang depan", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(gerbangDepan.id, gateRes.device.id)
        assertEquals(Command.SetOpenClose(true), gateRes.command)

        val unlockRes = parser.parse("buka kunci pintu utama", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(pintuUtama.id, unlockRes.device.id)
        assertEquals(Command.SetLock(false), unlockRes.command)
    }

    @Test
    fun `ambiguous device type returns Ambiguous result`() {
        val acTam = acKamar.copy(id = "dev_ac_2", name = "AC Ruang Tamu", roomId = "r_living", aliases = emptyList())
        val result = parser.parse("nyalakan AC", listOf(acKamar, acTam), allRooms)
        assertTrue(result is VoiceParseResult.Ambiguous)
        assertEquals(2, (result as VoiceParseResult.Ambiguous).candidates.size)
    }

    @Test
    fun `unknown device returns NoMatch`() {
        val result = parser.parse("nyalakan pemanas air", allDevices, allRooms)
        assertTrue(result is VoiceParseResult.NoMatch)
    }

    @Test
    fun `compound voice command matikan AC dan nyalakan lampu produces 2 commands`() {
        val results = parser.parseCompound("matikan AC dan nyalakan lampu", allDevices, allRooms)
        assertEquals(2, results.size)

        val first = results[0] as VoiceParseResult.Matched
        assertEquals(acKamar.id, first.device.id)
        assertEquals(Command.SetPower(false), first.command)

        val second = results[1] as VoiceParseResult.Matched
        assertEquals(lampuTeras.id, second.device.id)
        assertEquals(Command.SetPower(true), second.command)
    }

    @Test
    fun `TV remote implicit voice commands parse volume, mute, HDMI, Netflix, and YouTube`() {
        val volUp = parser.parse("naikkan volume", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(tvRuangTamu.id, volUp.device.id)
        assertEquals(Command.VolumeUp, volUp.command)

        val volDown = parser.parse("turunkan volume", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(tvRuangTamu.id, volDown.device.id)
        assertEquals(Command.VolumeDown, volDown.command)

        val muteTv = parser.parse("bisukan TV", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(tvRuangTamu.id, muteTv.device.id)
        assertEquals(Command.SetMute(true), muteTv.command)

        val hdmi1 = parser.parse("pindah ke HDMI 1", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(tvRuangTamu.id, hdmi1.device.id)
        assertEquals(Command.SetInputSource("HDMI_1"), hdmi1.command)

        val netflix = parser.parse("buka Netflix", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(tvRuangTamu.id, netflix.device.id)
        assertEquals(Command.LaunchApp("netflix", "Netflix"), netflix.command)

        val youtube = parser.parse("buka YouTube", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(tvRuangTamu.id, youtube.device.id)
        assertEquals(Command.LaunchApp("youtube.leanback.v4", "YouTube"), youtube.command)

        val channelNext = parser.parse("TV channel berikutnya", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(Command.ChannelUp, channelNext.command)

        val pauseTv = parser.parse("jeda TV", allDevices, allRooms) as VoiceParseResult.Matched
        assertEquals(Command.Media(com.masgumai.iot.core.model.MediaAction.PAUSE), pauseTv.command)
    }
}
