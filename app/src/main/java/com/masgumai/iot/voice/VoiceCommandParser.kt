package com.masgumai.iot.voice

import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.core.model.MediaAction
import com.masgumai.iot.core.model.Room
import javax.inject.Inject
import javax.inject.Singleton

sealed class VoiceParseResult {
    data class Matched(
        val device: Device,
        val command: Command,
        val matchedBy: String,
        val rawText: String
    ) : VoiceParseResult()

    data class Ambiguous(
        val candidates: List<Device>,
        val rawText: String
    ) : VoiceParseResult()

    data class NoMatch(
        val rawText: String,
        val reason: String
    ) : VoiceParseResult()
}

/**
 * Parser perintah suara berbasis kata kunci Bahasa Indonesia yang bekerja secara generik
 * pada nama perangkat, alias, ruangan, dan daftar Capability tanpa hardcode merek.
 */
@Singleton
class VoiceCommandParser @Inject constructor() {

    fun parse(
        transcript: String,
        devices: List<Device>,
        rooms: List<Room> = emptyList()
    ): VoiceParseResult {
        val normalized = normalize(transcript)
        if (normalized.isBlank()) {
            return VoiceParseResult.NoMatch(transcript, "Teks perintah suara kosong.")
        }
        if (devices.isEmpty()) {
            return VoiceParseResult.NoMatch(transcript, "Belum ada perangkat yang terdaftar.")
        }

        val roomMap = rooms.associateBy { it.id }
        val scoredDevices = devices.mapNotNull { device ->
            val match = scoreDeviceMatch(normalized, device, roomMap[device.roomId])
            if (match.first > 0) Triple(device, match.first, match.second) else null
        }.sortedByDescending { it.second }

        if (scoredDevices.isEmpty()) {
            // Fallback implisit khusus perintah spesifik TV/Media (mis. "buka Netflix", "naikkan volume", "pindah ke HDMI 1")
            return findImplicitCapabilityMatch(transcript, normalized, devices)
                ?: VoiceParseResult.NoMatch(
                    transcript,
                    "Tidak ditemukan perangkat yang cocok dengan \"$transcript\"."
                )
        }

        val topScore = scoredDevices.first().second
        val topCandidates = scoredDevices.filter { it.second == topScore }
        if (topCandidates.size > 1) {
            return VoiceParseResult.Ambiguous(
                candidates = topCandidates.map { it.first },
                rawText = transcript
            )
        }

        val targetDevice = topCandidates.first().first
        val matchedLabel = topCandidates.first().third
        val command = parseCommandForCapabilities(normalized, targetDevice.capabilities)
            ?: return VoiceParseResult.NoMatch(
                transcript,
                "Perangkat \"${targetDevice.name}\" ditemukan, tetapi aksi perintah tidak dikenali."
            )

        return VoiceParseResult.Matched(
            device = targetDevice,
            command = command,
            matchedBy = matchedLabel,
            rawText = transcript
        )
    }

    /**
     * Memecah ucapan majemuk pada kata penghubung "dan", "lalu", "kemudian", atau koma
     * menjadi beberapa segmen dan memproses masing-masing melalui [parse].
     */
    fun parseCompound(
        transcript: String,
        devices: List<Device>,
        rooms: List<Room> = emptyList()
    ): List<VoiceParseResult> {
        val segments = splitCompoundParts(transcript)
        if (segments.isEmpty()) {
            return listOf(parse(transcript, devices, rooms))
        }
        return segments.map { segment -> parse(segment, devices, rooms) }
    }

    private fun splitCompoundParts(transcript: String): List<String> {
        return transcript
            .split(Regex("""\s*(?:,|\bdan\b|\blalu\b|\bkemudian\b)\s*""", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }

    private fun findImplicitCapabilityMatch(
        rawTranscript: String,
        normalizedText: String,
        devices: List<Device>
    ): VoiceParseResult? {
        val matches = devices.mapNotNull { device ->
            val cmd = parseSpecificMediaOrTvCommand(normalizedText, device.capabilities)
            if (cmd != null) device to cmd else null
        }
        return when {
            matches.isEmpty() -> null
            matches.size == 1 -> {
                val (device, cmd) = matches.first()
                VoiceParseResult.Matched(
                    device = device,
                    command = cmd,
                    matchedBy = device.type.labelId,
                    rawText = rawTranscript
                )
            }
            else -> VoiceParseResult.Ambiguous(
                candidates = matches.map { it.first },
                rawText = rawTranscript
            )
        }
    }

    private fun scoreDeviceMatch(
        normalizedText: String,
        device: Device,
        room: Room?
    ): Pair<Int, String> {
        var bestScore = 0
        var bestSource = device.name

        val labels = buildList {
            add(device.name)
            addAll(device.aliases)
            if (room != null) {
                add("${device.type.labelId} ${room.name}")
                add("${device.name} ${room.name}")
            }
        }

        val inputWords = normalizedText.split(" ").filter { it.isNotBlank() }.toSet()

        for (label in labels) {
            val normLabel = normalize(label)
            if (normLabel.isBlank()) continue

            if (containsPhrase(normalizedText, normLabel)) {
                val score = 100 + normLabel.split(" ").size * 20 + normLabel.length
                if (score > bestScore) {
                    bestScore = score
                    bestSource = label
                }
            } else {
                val labelWords = normLabel.split(" ").filter { it.length >= 2 }
                if (labelWords.isNotEmpty() && labelWords.all { it in inputWords }) {
                    val score = 70 + labelWords.size * 15
                    if (score > bestScore) {
                        bestScore = score
                        bestSource = label
                    }
                }
            }
        }

        if (bestScore == 0) {
            val typeKeywords = typeKeywordsFor(device.type)
            for (kw in typeKeywords) {
                if (containsPhrase(normalizedText, kw)) {
                    val roomBonus = if (room != null && containsPhrase(normalizedText, normalize(room.name))) 40 else 0
                    val score = 30 + roomBonus
                    if (score > bestScore) {
                        bestScore = score
                        bestSource = device.type.labelId
                    }
                }
            }
        }

        return bestScore to bestSource
    }

    private fun parseSpecificMediaOrTvCommand(
        normalizedText: String,
        capabilities: List<Capability>
    ): Command? {
        // Aplikasi TV (cek lebih dulu sebelum OnOff "buka")
        capabilities.filterIsInstance<Capability.AppLauncher>().firstOrNull()?.let {
            parseAppLaunchCommand(normalizedText)?.let { return it }
        }

        // Volume TV / Audio
        capabilities.filterIsInstance<Capability.Volume>().firstOrNull()?.let {
            parseVolumeCommand(normalizedText)?.let { return it }
        }

        // Input source TV (mis. "pindah ke HDMI 1")
        capabilities.filterIsInstance<Capability.InputSource>().firstOrNull()?.let { inputCap ->
            val matchedInput = matchOption(normalizedText, inputCap.options)
            if (matchedInput != null) {
                return Command.SetInputSource(matchedInput)
            }
        }

        // Kontrol Channel TV
        capabilities.filterIsInstance<Capability.ChannelControl>().firstOrNull()?.let {
            if (containsAny(normalizedText, "channel naik", "naikkan channel", "channel atas", "channel berikutnya", "saluran berikutnya")) {
                return Command.ChannelUp
            }
            if (containsAny(normalizedText, "channel turun", "turunkan channel", "channel bawah", "channel sebelumnya", "saluran sebelumnya")) {
                return Command.ChannelDown
            }
        }

        // Kontrol Media TV
        capabilities.filterIsInstance<Capability.MediaControl>().firstOrNull()?.let {
            if (containsAny(normalizedText, "jeda", "pause")) {
                return Command.Media(MediaAction.PAUSE)
            }
            if (containsAny(normalizedText, "putar", "play", "lanjutkan")) {
                return Command.Media(MediaAction.PLAY)
            }
            if (containsAny(normalizedText, "mundur", "rewind")) {
                return Command.Media(MediaAction.REWIND)
            }
            if (containsAny(normalizedText, "maju cepat", "fast forward")) {
                return Command.Media(MediaAction.FASTFORWARD)
            }
        }

        return null
    }

    private fun parseCommandForCapabilities(
        normalizedText: String,
        capabilities: List<Capability>
    ): Command? {
        // 1. Kunci pintu harus dicek lebih dulu sebelum "buka" umum
        capabilities.filterIsInstance<Capability.LockUnlock>().firstOrNull()?.let {
            if (containsAny(normalizedText, "buka kunci", "lepas kunci", "unlock")) {
                return Command.SetLock(locked = false)
            }
            if (containsAny(normalizedText, "kunci", "lock")) {
                return Command.SetLock(locked = true)
            }
        }

        // 2. Aplikasi TV, Volume, Input, Channel, Media (dicek sebelum OnOff agar "buka Netflix" tidak dianggap SetPower)
        parseSpecificMediaOrTvCommand(normalizedText, capabilities)?.let { return it }

        // 3. Suhu AC
        capabilities.filterIsInstance<Capability.Temperature>().firstOrNull()?.let { tempCap ->
            val number = extractNumberAfterKeyword(normalizedText, listOf("suhu", "temperatur", "derajat", "ke", "set"))
                ?: extractStandaloneNumberInRange(normalizedText, tempCap.min..tempCap.max)
            if (number != null && !containsAny(normalizedText, "volume", "persen", "%", "hdmi", "kecerahan")) {
                return Command.SetTemperature(number.coerceIn(tempCap.min, tempCap.max))
            }
        }

        // 4. Kecerahan / Dimmer
        capabilities.filterIsInstance<Capability.Dimmer>().firstOrNull()?.let { dimCap ->
            if (containsAny(normalizedText, "kecerahan", "redup", "redupkan", "terang", "terangkan", "dimmer", "persen")) {
                val number = extractFirstNumber(normalizedText)
                if (number != null) {
                    return Command.SetBrightness(number.coerceIn(dimCap.min, dimCap.max))
                }
            }
        }

        // 5. Posisi persen (gorden / gerbang)
        capabilities.filterIsInstance<Capability.PositionPercent>().firstOrNull()?.let {
            if (containsAny(normalizedText, "posisi", "persen")) {
                val number = extractFirstNumber(normalizedText)
                if (number != null) {
                    return Command.SetPositionPercent(number.coerceIn(0, 100))
                }
            }
        }

        // 6. Mode perangkat (AC / Kipas / dll.)
        capabilities.filterIsInstance<Capability.Mode>().firstOrNull()?.let { modeCap ->
            if (containsAny(normalizedText, "mode", "dingin", "cool", "kering", "dry", "panas", "heat", "otomatis", "auto", "fan")) {
                val mapped = mapIndonesianMode(normalizedText, modeCap.options)
                if (mapped != null) return Command.SetMode(mapped)
            }
        }

        // 7. Kecepatan kipas
        capabilities.filterIsInstance<Capability.FanSpeed>().firstOrNull()?.let { fanCap ->
            if (containsAny(normalizedText, "kipas", "angin", "kecepatan", "speed", "pelan", "sedang", "kencang", "tinggi", "rendah")) {
                val mapped = mapIndonesianFanSpeed(normalizedText, fanCap.options)
                if (mapped != null) return Command.SetFanSpeed(mapped)
            }
        }

        // 7.5 Kontrol tambahan AC bila dilaporkan oleh perangkat
        capabilities.filterIsInstance<Capability.DisplayLight>().firstOrNull()?.let {
            if (containsAny(normalizedText, "lampu display", "lampu layar", "display ac", "layar ac", "lampu ac")) {
                if (containsAny(normalizedText, "matikan", "padamkan", "mati", "nonaktifkan", "off")) {
                    return Command.SetDisplayLight(on = false)
                }
                if (containsAny(normalizedText, "nyalakan", "hidupkan", "hidup", "nyala", "aktifkan", "on")) {
                    return Command.SetDisplayLight(on = true)
                }
            }
        }
        capabilities.filterIsInstance<Capability.TurboMode>().firstOrNull()?.let {
            if (containsAny(normalizedText, "turbo")) {
                if (containsAny(normalizedText, "matikan", "nonaktifkan", "off")) {
                    return Command.SetTurbo(on = false)
                }
                return Command.SetTurbo(on = true)
            }
        }
        capabilities.filterIsInstance<Capability.QuietMode>().firstOrNull()?.let {
            if (containsAny(normalizedText, "senyap", "quiet", "hening")) {
                if (containsAny(normalizedText, "matikan", "nonaktifkan", "off")) {
                    return Command.SetQuiet(on = false)
                }
                return Command.SetQuiet(on = true)
            }
        }
        capabilities.filterIsInstance<Capability.VerticalSwing>().firstOrNull()?.let { swingCap ->
            if (containsAny(normalizedText, "swing", "ayun", "ayunan")) {
                val matched = matchOption(normalizedText, swingCap.options)
                if (matched != null) return Command.SetVerticalSwing(matched)
                if (containsAny(normalizedText, "matikan", "off", "mati")) {
                    return Command.SetVerticalSwing("Mati")
                }
                if (containsAny(normalizedText, "nyalakan", "hidupkan", "aktifkan", "penuh", "on")) {
                    return Command.SetVerticalSwing("Penuh")
                }
            }
        }

        // 8. Buka / Tutup (gerbang, tirai)
        capabilities.filterIsInstance<Capability.OpenClose>().firstOrNull()?.let {
            if (containsAny(normalizedText, "buka", "open")) {
                return Command.SetOpenClose(open = true)
            }
            if (containsAny(normalizedText, "tutup", "close")) {
                return Command.SetOpenClose(open = false)
            }
        }

        // 8.5. Live View Kamera CCTV
        capabilities.filterIsInstance<Capability.VideoStream>().firstOrNull()?.let {
            if (containsAny(normalizedText, "lihat", "tampilkan", "live", "pantau", "buka")) {
                return Command.StartStream
            }
            if (containsAny(normalizedText, "tutup", "henti", "stop", "matikan")) {
                return Command.StopStream
            }
        }

        // 9. Robot Pembersih
        capabilities.filterIsInstance<Capability.VacuumControl>().firstOrNull()?.let {
            if (containsAny(normalizedText, "mulai", "bersihkan", "sapu", "start")) {
                return Command.VacuumStart
            }
            if (containsAny(normalizedText, "jeda", "pause", "berhenti")) {
                return Command.VacuumPause
            }
            if (containsAny(normalizedText, "dock", "kembali", "pulang", "isi daya", "cas")) {
                return Command.VacuumDock
            }
        }

        // 10. On/Off umum
        capabilities.filterIsInstance<Capability.OnOff>().firstOrNull()?.let {
            if (containsAny(normalizedText, "nyalakan", "hidupkan", "hidup", "nyala", "aktifkan", "buka", "on")) {
                return Command.SetPower(on = true)
            }
            if (containsAny(normalizedText, "matikan", "padamkan", "mati", "nonaktifkan", "tutup", "off")) {
                return Command.SetPower(on = false)
            }
        }

        return null
    }

    private fun parseVolumeCommand(normalizedText: String): Command? {
        if (containsAny(normalizedText, "unmute", "aktifkan suara", "nyalakan suara", "buka suara")) {
            return Command.SetMute(muted = false)
        }
        if (containsAny(normalizedText, "mute", "bisukan", "senyapkan", "matikan suara")) {
            return Command.SetMute(muted = true)
        }
        if (containsAny(normalizedText, "naikkan volume", "volume naik", "besarkan volume", "keraskan suara", "besarkan suara", "tambah volume")) {
            return Command.VolumeUp
        }
        if (containsAny(normalizedText, "turunkan volume", "volume turun", "kecilkan volume", "pelankan suara", "kecilkan suara", "kurangi volume")) {
            return Command.VolumeDown
        }
        if (containsAny(normalizedText, "volume", "suara")) {
            extractFirstNumber(normalizedText)?.let { vol ->
                return Command.SetVolume(vol.coerceIn(0, 100))
            }
        }
        return null
    }

    private fun parseAppLaunchCommand(normalizedText: String): Command? {
        val knownApps = listOf(
            Triple(listOf("netflix"), "netflix", "Netflix"),
            Triple(listOf("youtube", "you tube"), "youtube.leanback.v4", "YouTube"),
            Triple(listOf("prime video", "amazon prime", "prime"), "amazon", "Prime Video"),
            Triple(listOf("disney", "disney plus", "hotstar"), "com.disney.disneyplus-prod", "Disney+"),
            Triple(listOf("vidio"), "com.vidio.android.tv", "Vidio"),
            Triple(listOf("spotify"), "spotify-beehive", "Spotify")
        )
        for ((keywords, appId, label) in knownApps) {
            if (keywords.any { containsPhrase(normalizedText, it) }) {
                return Command.LaunchApp(appId = appId, appName = label)
            }
        }
        return null
    }

    private fun mapIndonesianMode(text: String, options: List<String>): String? {
        val direct = matchOption(text, options)
        if (direct != null) return direct

        val synonyms = mapOf(
            "dingin" to "cool",
            "sejuk" to "cool",
            "kering" to "dry",
            "lembab" to "dry",
            "kipas" to "fan",
            "angin" to "fan",
            "panas" to "heat",
            "hangat" to "heat",
            "otomatis" to "auto"
        )
        for ((indo, eng) in synonyms) {
            if (containsPhrase(text, indo)) {
                options.firstOrNull { it.equals(eng, ignoreCase = true) }?.let { return it }
            }
        }
        return null
    }

    private fun mapIndonesianFanSpeed(text: String, options: List<String>): String? {
        val direct = matchOption(text, options)
        if (direct != null) return direct

        val synonyms = mapOf(
            "pelan" to "low",
            "rendah" to "low",
            "kecil" to "low",
            "sedang" to "medium",
            "normal" to "medium",
            "kencang" to "high",
            "cepat" to "high",
            "tinggi" to "high",
            "maksimal" to "high",
            "otomatis" to "auto"
        )
        for ((indo, eng) in synonyms) {
            if (containsPhrase(text, indo)) {
                options.firstOrNull { it.equals(eng, ignoreCase = true) }?.let { return it }
            }
        }
        return null
    }

    private fun matchOption(text: String, options: List<String>): String? {
        val compactText = text.replace(" ", "")
        return options.firstOrNull { option ->
            val normOpt = normalize(option)
            containsPhrase(text, normOpt) || compactText.contains(normOpt.replace(" ", ""))
        }
    }

    private fun typeKeywordsFor(type: DeviceType): List<String> = when (type) {
        DeviceType.AC -> listOf("ac", "pendingin")
        DeviceType.TV -> listOf("tv", "televisi", "smart tv")
        DeviceType.LIGHT -> listOf("lampu", "lamp")
        DeviceType.FAN -> listOf("kipas", "fan")
        DeviceType.CAMERA -> listOf("kamera", "cctv")
        DeviceType.GATE -> listOf("gerbang", "pagar")
        DeviceType.DOOR_LOCK -> listOf("pintu", "kunci pintu", "smart lock")
        DeviceType.VACUUM -> listOf("vakum", "vacuum", "robot pembersih")
        DeviceType.SWITCH -> listOf("saklar", "stopkontak")
        DeviceType.SENSOR -> listOf("sensor")
        DeviceType.CUSTOM -> emptyList()
    }

    private fun extractNumberAfterKeyword(text: String, keywords: List<String>): Int? {
        for (kw in keywords) {
            val regex = Regex("""\b$kw\s+(\d{1,3})\b""")
            val match = regex.find(text)
            if (match != null) {
                return match.groupValues[1].toIntOrNull()
            }
        }
        return null
    }

    private fun extractStandaloneNumberInRange(text: String, range: IntRange): Int? {
        return Regex("""\b(\d{1,3})\b""")
            .findAll(text)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .firstOrNull { it in range }
    }

    private fun extractFirstNumber(text: String): Int? {
        return Regex("""\b(\d{1,3})\b""").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun containsAny(text: String, vararg phrases: String): Boolean =
        phrases.any { containsPhrase(text, it) }

    private fun containsPhrase(text: String, phrase: String): Boolean {
        val escaped = Regex.escape(phrase.trim())
        return Regex("""(?:^|\s)$escaped(?:\s|$)""").containsMatchIn(text)
    }

    private fun normalize(input: String): String {
        return input
            .lowercase()
            .replace("%", " persen ")
            .replace("°c", " derajat ")
            .replace("°", " derajat ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
