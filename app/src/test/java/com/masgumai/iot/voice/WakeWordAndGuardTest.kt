package com.masgumai.iot.voice

import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.core.model.Room
import com.masgumai.iot.data.preferences.UserPreferences
import com.masgumai.iot.data.preferences.VoiceControlMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordAndGuardTest {

    private val parser = VoiceCommandParser()

    private val acDevice = Device(
        id = "dev_ac",
        name = "AC Kamar",
        type = DeviceType.AC,
        driverId = "gree_ac",
        roomId = "r_bed",
        address = "192.168.1.20",
        capabilities = listOf(Capability.OnOff, Capability.Temperature(16, 30, 1))
    )

    private val lampDevice = Device(
        id = "dev_lamp",
        name = "Lampu Teras",
        type = DeviceType.LIGHT,
        driverId = "generic_http",
        roomId = null,
        address = "192.168.1.40",
        capabilities = listOf(Capability.OnOff)
    )

    private val gateDevice = Device(
        id = "dev_gate",
        name = "Gerbang Depan",
        type = DeviceType.GATE,
        driverId = "smart_gate",
        roomId = null,
        address = "192.168.1.50",
        capabilities = listOf(Capability.OpenClose)
    )

    private val doorDevice = Device(
        id = "dev_door",
        name = "Pintu Utama",
        type = DeviceType.DOOR_LOCK,
        driverId = "smart_lock",
        roomId = null,
        address = "192.168.1.51",
        capabilities = listOf(Capability.LockUnlock)
    )

    private val cctvDevice = Device(
        id = "dev_cctv",
        name = "CCTV Depan",
        type = DeviceType.CAMERA,
        driverId = "onvif_camera",
        roomId = null,
        address = "192.168.1.60",
        capabilities = listOf(Capability.VideoStream("rtsp://192.168.1.60/stream1"))
    )

    private val devices = listOf(acDevice, lampDevice, gateDevice, doorDevice, cctvDevice)
    private val rooms = listOf(Room(id = "r_bed", name = "Kamar"))

    @Test
    fun `wake word matcher accepts Halo MasGum and common phonetic variants`() {
        val accepted = listOf(
            "Halo MasGum",
            "hallo mas gum",
            "halo mas gam",
            "hello masgum",
            "Halo Mas Gum!",
            "eh halo masgum tolong"
        )
        accepted.forEach { phrase ->
            val result = WakeWordMatcher.matchAndExtract(phrase)
            assertTrue("Seharusnya cocok untuk: $phrase", result.matched)
        }
    }

    @Test
    fun `wake word matcher supports custom trained alias`() {
        val customAliases = WakeWordMatcher.DEFAULT_ALIASES + "hai masgum"
        val res = WakeWordMatcher.matchAndExtract("Hai MasGum, nyalakan lampu", customAliases)
        assertTrue(res.matched)
        assertEquals("nyalakan lampu", res.trailingCommand)
    }

    @Test
    fun `wake word matcher rejects unrelated phrases and empty strings`() {
        val rejected = listOf(
            "",
            "   ",
            "halo semua",
            "nyalakan lampu ruang tamu",
            "selamat pagi teman",
            "masak gulai ayam"
        )
        rejected.forEach { phrase ->
            val result = WakeWordMatcher.matchAndExtract(phrase)
            assertFalse("Seharusnya ditolak untuk: '$phrase'", result.matched)
        }
    }

    @Test
    fun `wake word separates inline command and preserves compound commands`() {
        val single = WakeWordMatcher.matchAndExtract("Halo MasGum, matikan AC")
        assertTrue(single.matched)
        assertEquals("matikan AC", single.trailingCommand)

        val singleParsed = parser.parseCompound(single.trailingCommand!!, devices, rooms)
        assertEquals(1, singleParsed.size)
        val matchedAc = singleParsed.first() as VoiceParseResult.Matched
        assertEquals(acDevice.id, matchedAc.device.id)
        assertEquals(Command.SetPower(false), matchedAc.command)

        val compound = WakeWordMatcher.matchAndExtract("Hallo mas gum matikan AC dan nyalakan lampu")
        assertTrue(compound.matched)
        assertEquals("matikan AC dan nyalakan lampu", compound.trailingCommand)

        val compoundParsed = parser.parseCompound(compound.trailingCommand!!, devices, rooms)
        assertEquals(2, compoundParsed.size)
        assertEquals(Command.SetPower(false), (compoundParsed[0] as VoiceParseResult.Matched).command)
        assertEquals(Command.SetPower(true), (compoundParsed[1] as VoiceParseResult.Matched).command)
    }

    @Test
    fun `wake word alone yields null trailingCommand`() {
        val onlyWake = WakeWordMatcher.matchAndExtract("Halo MasGum")
        assertTrue(onlyWake.matched)
        assertNull(onlyWake.trailingCommand)
    }

    @Test
    fun `sensitive commands never execute directly from background voice`() {
        // Buka gerbang -> WAJIB butuh konfirmasi biometrik via notifikasi
        val gateOpenCmd = (parser.parse("buka gerbang depan", devices, rooms) as VoiceParseResult.Matched).command
        assertTrue(SensitiveVoiceCommandGuard.isSensitiveFromBackground(gateDevice, gateOpenCmd))
        assertEquals(
            "Konfirmasi buka gerbang",
            SensitiveVoiceCommandGuard.notificationTitleFor(gateDevice, gateOpenCmd)
        )

        // Tutup gerbang -> aman
        val gateCloseCmd = (parser.parse("tutup gerbang depan", devices, rooms) as VoiceParseResult.Matched).command
        assertFalse(SensitiveVoiceCommandGuard.isSensitiveFromBackground(gateDevice, gateCloseCmd))

        // Buka kunci pintu -> WAJIB butuh konfirmasi biometrik via notifikasi
        val unlockCmd = (parser.parse("buka kunci pintu utama", devices, rooms) as VoiceParseResult.Matched).command
        assertTrue(SensitiveVoiceCommandGuard.isSensitiveFromBackground(doorDevice, unlockCmd))
        assertEquals(
            "Konfirmasi buka kunci pintu",
            SensitiveVoiceCommandGuard.notificationTitleFor(doorDevice, unlockCmd)
        )

        // Kunci pintu -> aman
        val lockCmd = (parser.parse("kunci pintu utama", devices, rooms) as VoiceParseResult.Matched).command
        assertFalse(SensitiveVoiceCommandGuard.isSensitiveFromBackground(doorDevice, lockCmd))

        // Lihat CCTV -> WAJIB butuh konfirmasi biometrik via notifikasi
        val cctvCmd = (parser.parse("lihat CCTV depan", devices, rooms) as VoiceParseResult.Matched).command
        assertEquals(Command.StartStream, cctvCmd)
        assertTrue(SensitiveVoiceCommandGuard.isSensitiveFromBackground(cctvDevice, cctvCmd))
        assertEquals(
            "Konfirmasi lihat CCTV",
            SensitiveVoiceCommandGuard.notificationTitleFor(cctvDevice, cctvCmd)
        )

        // Perintah biasa -> aman
        assertFalse(SensitiveVoiceCommandGuard.isSensitiveFromBackground(acDevice, Command.SetPower(false)))
    }

    @Test
    fun `power saving options default to off and enforce conditions when enabled`() {
        val defaultPrefs = UserPreferences(voiceControlMode = VoiceControlMode.ALWAYS_ON_24H)
        // Semua opsi hemat daya default false -> tetap aktif meski bukan WiFi dan tidak cas
        val defaultEval = VoiceConditionEvaluator.evaluate(
            preferences = defaultPrefs,
            isWifiConnected = false,
            isCharging = false,
            nowMillis = 1000L,
            currentMinutesOfDay = 2 * 60
        )
        assertTrue(defaultEval.allowed)

        // Paused
        val pausedEval = VoiceConditionEvaluator.evaluate(
            preferences = defaultPrefs.copy(voicePausedUntilMillis = 5000L),
            isWifiConnected = true,
            isCharging = true,
            nowMillis = 1000L
        )
        assertFalse(pausedEval.allowed)

        // WiFi only
        val wifiBlocked = VoiceConditionEvaluator.evaluate(
            preferences = defaultPrefs.copy(voiceOnlyOnWifi = true),
            isWifiConnected = false,
            isCharging = true
        )
        assertFalse(wifiBlocked.allowed)

        // Charging only
        val chargeBlocked = VoiceConditionEvaluator.evaluate(
            preferences = defaultPrefs.copy(voiceOnlyWhileCharging = true),
            isWifiConnected = true,
            isCharging = false
        )
        assertFalse(chargeBlocked.allowed)

        // Jadwal melewati tengah malam (22:00 - 06:00)
        val schedulePrefs = defaultPrefs.copy(
            voiceScheduleEnabled = true,
            voiceScheduleStartMinutes = 22 * 60,
            voiceScheduleEndMinutes = 6 * 60
        )
        assertTrue(
            VoiceConditionEvaluator.evaluate(
                preferences = schedulePrefs,
                isWifiConnected = true,
                isCharging = true,
                currentMinutesOfDay = 23 * 60
            ).allowed
        )
        assertFalse(
            VoiceConditionEvaluator.evaluate(
                preferences = schedulePrefs,
                isWifiConnected = true,
                isCharging = true,
                currentMinutesOfDay = 12 * 60
            ).allowed
        )
    }
}
