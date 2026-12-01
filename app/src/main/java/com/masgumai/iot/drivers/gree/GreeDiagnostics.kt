package com.masgumai.iot.drivers.gree

import com.masgumai.iot.transport.UdpPacket
import com.masgumai.iot.transport.UdpTransport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class DiagnosticStepStatus(val badgeLabel: String) {
    PENDING("Menunggu"),
    RUNNING("Memeriksa..."),
    PASS("LULUS"),
    FAIL("GAGAL")
}

data class GreeDiagnosticStep(
    val id: String,
    val code: String,
    val title: String,
    val detail: String = "Belum dijalankan",
    val status: DiagnosticStepStatus = DiagnosticStepStatus.PENDING
)

data class GreeDiagnosticsState(
    val isRunning: Boolean = false,
    val targetIpInput: String = "",
    val steps: List<GreeDiagnosticStep> = GreeDiagnosticsReportFormatter.initialSteps(),
    val detectedIp: String? = null,
    val detectedMac: String? = null,
    val detectedVer: String? = null,
    val detectedProtocol: String? = null,
    val copyableReport: String = ""
)

object GreeDiagnosticsReportFormatter {
    fun initialSteps(): List<GreeDiagnosticStep> = listOf(
        GreeDiagnosticStep("wifi", "a", "Terhubung WiFi & Subnet Lokal"),
        GreeDiagnosticStep("broadcast", "b", "Scan Broadcast UDP (port 7000)"),
        GreeDiagnosticStep("unicast", "c", "Scan Unicast Subnet /24 (port 7000)"),
        GreeDiagnosticStep("raw_count", "d", "Jumlah Respons Mentah & Dekripsi"),
        GreeDiagnosticStep("protocol", "e", "Versi Protokol Terdeteksi"),
        GreeDiagnosticStep("bind", "f", "Bind Perangkat (Scan + Bind)"),
        GreeDiagnosticStep("status", "g", "Baca Status AC Gree")
    )

    /**
     * Menyusun laporan diagnosa aman tanpa pernah menyertakan kunci AES, password, atau token.
     */
    fun buildSafeReport(
        state: GreeDiagnosticsState,
        timestampMillis: Long = System.currentTimeMillis()
    ): String {
        val timeFormatted = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMillis))
        return buildString {
            appendLine("=== Laporan Diagnosa AC Gree — IoT by MasGum.Ai ===")
            appendLine("Waktu: $timeFormatted")
            appendLine("IP Target / Terdeteksi: ${state.detectedIp ?: state.targetIpInput.ifBlank { "-" }}")
            appendLine("MAC: ${state.detectedMac ?: "-"}")
            appendLine("Firmware 'ver': ${state.detectedVer ?: "-"}")
            appendLine("Versi Protokol: ${state.detectedProtocol ?: "-"}")
            appendLine()
            appendLine("Hasil Langkah Diagnosa:")
            state.steps.forEach { step ->
                appendLine("(${step.code}) [${step.status.badgeLabel}] ${step.title}: ${step.detail}")
            }
            appendLine()
            appendLine("Catatan keamanan: Kunci enkripsi, password, dan token sengaja tidak disertakan.")
        }
    }
}

@Singleton
class GreeDiagnosticsRunner @Inject constructor(
    private val udpTransport: UdpTransport,
    private val greeDriver: GreeDriver,
    private val protocolV1: GreeProtocolV1,
    private val protocolV2: GreeProtocolV2
) {
    suspend fun runDiagnostics(
        optionalTargetIp: String,
        onUpdate: (GreeDiagnosticsState) -> Unit
    ): GreeDiagnosticsState {
        var current = GreeDiagnosticsState(
            isRunning = true,
            targetIpInput = optionalTargetIp.trim(),
            steps = GreeDiagnosticsReportFormatter.initialSteps()
        )
        onUpdate(current)

        fun updateStep(stepId: String, status: DiagnosticStepStatus, detail: String) {
            current = current.copy(
                steps = current.steps.map { step ->
                    if (step.id == stepId) step.copy(status = status, detail = detail) else step
                }
            )
            onUpdate(current)
        }

        // (a) Terhubung WiFi dan subnet
        updateStep("wifi", DiagnosticStepStatus.RUNNING, "Memeriksa antarmuka WiFi & subnet /24...")
        val wifiInfo = udpTransport.activeWifiSubnetInfo()
        if (wifiInfo == null) {
            updateStep(
                "wifi",
                DiagnosticStepStatus.FAIL,
                "HP tidak terhubung ke WiFi IPv4 lokal (pastikan WiFi aktif, bukan hanya data seluler)."
            )
            val failed = markRemainingFailed(current, "Dilewati karena WiFi lokal tidak tersedia.")
            val finalized = failed.copy(
                isRunning = false,
                copyableReport = GreeDiagnosticsReportFormatter.buildSafeReport(failed)
            )
            onUpdate(finalized)
            return finalized
        }
        updateStep(
            "wifi",
            DiagnosticStepStatus.PASS,
            "Terhubung ke WiFi lokal ${wifiInfo.localIp} (subnet ${wifiInfo.subnetPrefix}.0/24)"
        )

        val scanPayload = GreeProtocolCodec.SCAN_REQUEST_JSON.toByteArray(Charsets.UTF_8)
        val rawPackets = mutableListOf<UdpPacket>()

        // (b) Scan broadcast
        updateStep("broadcast", DiagnosticStepStatus.RUNNING, "Mengirim broadcast {\"t\":\"scan\"} ke 255.255.255.255:7000...")
        val broadcastPackets = mutableListOf<UdpPacket>()
        udpTransport.broadcastAndCollect(
            targetHost = "255.255.255.255",
            targetPort = GreeDriver.GREE_PORT,
            payload = scanPayload,
            timeoutMs = 2400L,
            repeatCount = 2
        ).collect { pkt ->
            if (broadcastPackets.none { it.sourceIp == pkt.sourceIp }) {
                broadcastPackets += pkt
            }
            if (rawPackets.none { it.sourceIp == pkt.sourceIp }) {
                rawPackets += pkt
            }
        }
        if (broadcastPackets.isNotEmpty()) {
            updateStep(
                "broadcast",
                DiagnosticStepStatus.PASS,
                "Menerima ${broadcastPackets.size} respons broadcast (${broadcastPackets.joinToString { it.sourceIp }})"
            )
        } else {
            updateStep(
                "broadcast",
                DiagnosticStepStatus.FAIL,
                "0 respons broadcast (router mungkin memblokir UDP broadcast atau AC tidak merespons)."
            )
        }

        // (c) Scan unicast (/24 atau IP target spesifik bila diisi)
        val trimmedTargetIp = optionalTargetIp.trim()
        val unicastPackets = mutableListOf<UdpPacket>()
        if (trimmedTargetIp.isNotBlank()) {
            updateStep("unicast", DiagnosticStepStatus.RUNNING, "Menguji unicast ke IP target $trimmedTargetIp:7000...")
            udpTransport.sendAndReceiveOnWifi(
                wifiNetwork = wifiInfo.network,
                host = trimmedTargetIp,
                port = GreeDriver.GREE_PORT,
                payload = scanPayload,
                timeoutMs = 1500L
            ).onSuccess { pkt ->
                unicastPackets += pkt
                if (rawPackets.none { it.sourceIp == pkt.sourceIp }) {
                    rawPackets += pkt
                }
            }
        } else {
            updateStep("unicast", DiagnosticStepStatus.RUNNING, "Menyapu unicast subnet ${wifiInfo.subnetPrefix}.1-254 (maks 32 paralel)...")
            udpTransport.sweepUdpPortOnWifi(
                wifiInfo = wifiInfo,
                port = GreeDriver.GREE_PORT,
                payload = scanPayload,
                timeoutMs = 380L,
                maxConcurrency = 32
            ).collect { pkt ->
                if (unicastPackets.none { it.sourceIp == pkt.sourceIp }) {
                    unicastPackets += pkt
                }
                if (rawPackets.none { it.sourceIp == pkt.sourceIp }) {
                    rawPackets += pkt
                }
            }
        }

        if (unicastPackets.isNotEmpty()) {
            updateStep(
                "unicast",
                DiagnosticStepStatus.PASS,
                "Menerima ${unicastPackets.size} respons unicast (${unicastPackets.joinToString { it.sourceIp }})"
            )
        } else {
            updateStep(
                "unicast",
                DiagnosticStepStatus.FAIL,
                if (trimmedTargetIp.isNotBlank()) {
                    "Tidak ada balasan unicast dari $trimmedTargetIp:7000."
                } else {
                    "0 respons unicast pada subnet ${wifiInfo.subnetPrefix}.0/24 port 7000."
                }
            )
        }

        // (d) Jumlah respons mentah & dekripsi
        updateStep("raw_count", DiagnosticStepStatus.RUNNING, "Menganalisis ${rawPackets.size} respons mentah port 7000...")
        val decodedSuccesses = mutableListOf<Pair<String, GreeScanDecodeResult.Success>>()
        val decryptionFailures = mutableListOf<Pair<String, GreeScanDecodeResult.DecryptionFailed>>()
        var nonGreeCount = 0

        rawPackets.forEach { pkt ->
            when (val res = GreeProtocolCodec.decodeScanResponse(pkt.text, GreeProtocolMode.AUTO, protocolV1, protocolV2)) {
                is GreeScanDecodeResult.Success -> decodedSuccesses += pkt.sourceIp to res
                is GreeScanDecodeResult.DecryptionFailed -> decryptionFailures += pkt.sourceIp to res
                GreeScanDecodeResult.NotGreePacket -> nonGreeCount++
            }
        }

        when {
            rawPackets.isEmpty() -> {
                updateStep(
                    "raw_count",
                    DiagnosticStepStatus.FAIL,
                    "Tidak ada respons UDP sama sekali dari port 7000 (0 paket mentah)."
                )
            }
            decodedSuccesses.isEmpty() && decryptionFailures.isNotEmpty() -> {
                val failIps = decryptionFailures.joinToString { "${it.first} (${it.second.errorSummary})" }
                updateStep(
                    "raw_count",
                    DiagnosticStepStatus.FAIL,
                    "${rawPackets.size} respons mentah diterima, namun ${decryptionFailures.size} gagal dekripsi: $failIps"
                )
                current = current.copy(
                    detectedIp = decryptionFailures.first().first,
                    detectedMac = decryptionFailures.first().second.cid
                )
            }
            decodedSuccesses.isEmpty() -> {
                updateStep(
                    "raw_count",
                    DiagnosticStepStatus.FAIL,
                    "${rawPackets.size} respons diterima, namun bukan format paket Gree ($nonGreeCount bukan Gree)."
                )
            }
            else -> {
                val failNote = if (decryptionFailures.isNotEmpty()) {
                    ", ${decryptionFailures.size} gagal dekripsi"
                } else {
                    ""
                }
                updateStep(
                    "raw_count",
                    DiagnosticStepStatus.PASS,
                    "${rawPackets.size} respons mentah diterima: ${decodedSuccesses.size} valid didekripsi$failNote."
                )
            }
        }

        // Pilih target perangkat pertama yang berhasil (prioritaskan IP target jika diisi)
        val selected = if (trimmedTargetIp.isNotBlank()) {
            decodedSuccesses.firstOrNull { it.first == trimmedTargetIp } ?: decodedSuccesses.firstOrNull()
        } else {
            decodedSuccesses.firstOrNull()
        }

        if (selected == null) {
            updateStep(
                "protocol",
                DiagnosticStepStatus.FAIL,
                if (decryptionFailures.isNotEmpty()) {
                    val hasTag = decryptionFailures.first().second.hasTag
                    "Tidak terdekripsi (field 'tag': ${if (hasTag) "ada / indikasi V2" else "tidak ada / indikasi V1"})."
                } else {
                    "Tidak ada perangkat Gree terdeteksi untuk membaca versi protokol."
                }
            )
            updateStep("bind", DiagnosticStepStatus.FAIL, "Dilewati karena scan tidak berhasil mendekripsi perangkat.")
            updateStep("status", DiagnosticStepStatus.FAIL, "Dilewati karena bind belum dijalankan.")

            val finalized = current.copy(
                isRunning = false,
                copyableReport = GreeDiagnosticsReportFormatter.buildSafeReport(current)
            )
            onUpdate(finalized)
            return finalized
        }

        val (targetIp, scanInfo) = selected
        current = current.copy(
            detectedIp = targetIp,
            detectedMac = scanInfo.mac,
            detectedVer = scanInfo.firmwareVer,
            detectedProtocol = scanInfo.version.displayLabel
        )
        onUpdate(current)

        // (e) Versi protokol terdeteksi
        updateStep(
            "protocol",
            DiagnosticStepStatus.PASS,
            "${scanInfo.version.displayLabel} • IP $targetIp • MAC ${scanInfo.mac} • ver=${scanInfo.firmwareVer ?: "-"}"
        )

        // (f) Bind (scan + bind langsung tanpa menyimpan kunci ke laporan)
        updateStep("bind", DiagnosticStepStatus.RUNNING, "Mengirim scan + bind ke $targetIp...")
        val bindResult = greeDriver.scanAndBindOnceForDiagnostics(
            address = targetIp,
            fallbackMac = scanInfo.mac,
            mode = GreeProtocolMode.AUTO,
            hintedVersion = scanInfo.version
        )
        if (bindResult.isFailure) {
            val err = bindResult.exceptionOrNull()?.localizedMessage ?: "Gagal melakukan bind"
            updateStep("bind", DiagnosticStepStatus.FAIL, "Bind gagal pada $targetIp: $err")
            updateStep("status", DiagnosticStepStatus.FAIL, "Dilewati karena bind gagal.")
            val finalized = current.copy(
                isRunning = false,
                copyableReport = GreeDiagnosticsReportFormatter.buildSafeReport(current)
            )
            onUpdate(finalized)
            return finalized
        }

        val (boundVersion, ephemeralKey) = bindResult.getOrThrow()
        current = current.copy(detectedProtocol = boundVersion.displayLabel)
        updateStep(
            "bind",
            DiagnosticStepStatus.PASS,
            "Bind berhasil lewat ${boundVersion.displayLabel} (kunci sesi diterima & disembunyikan)."
        )

        // (g) Baca status
        updateStep("status", DiagnosticStepStatus.RUNNING, "Membaca status perangkat dari $targetIp...")
        val statusRes = greeDriver.readStatusOnceForDiagnostics(
            address = targetIp,
            mac = scanInfo.mac,
            key = ephemeralKey,
            version = boundVersion
        )
        statusRes.onSuccess { values ->
            val powText = when (values["Pow"]) {
                1 -> "Menyala"
                0 -> "Mati"
                else -> "-"
            }
            val tempText = values["SetTem"]?.let { "${it}°C" } ?: "-"
            val extraCols = listOf("Lig", "Tur", "Quiet", "SwUpDn").filter { it in values.keys }
            val extraLabel = if (extraCols.isNotEmpty()) {
                " • Kontrol tambahan: ${extraCols.joinToString(", ")}"
            } else {
                ""
            }
            updateStep(
                "status",
                DiagnosticStepStatus.PASS,
                "Status terbaca (${values.size} parameter: Daya=$powText, Suhu=$tempText$extraLabel)."
            )
        }.onFailure { err ->
            updateStep(
                "status",
                DiagnosticStepStatus.FAIL,
                "Gagal membaca status AC: ${err.localizedMessage ?: "Timeout / dekripsi gagal"}"
            )
        }

        val finalized = current.copy(
            isRunning = false,
            copyableReport = GreeDiagnosticsReportFormatter.buildSafeReport(current)
        )
        onUpdate(finalized)
        return finalized
    }

    private fun markRemainingFailed(
        state: GreeDiagnosticsState,
        reason: String
    ): GreeDiagnosticsState {
        return state.copy(
            steps = state.steps.map { step ->
                if (step.status == DiagnosticStepStatus.PENDING) {
                    step.copy(status = DiagnosticStepStatus.FAIL, detail = reason)
                } else {
                    step
                }
            }
        )
    }
}
