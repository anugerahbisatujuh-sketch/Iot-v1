package com.masgumai.iot.drivers.onvif

import android.net.Network
import com.masgumai.iot.transport.UdpTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

data class RtspTemplate(
    val label: String,
    val path: String,
    val isSubStream: Boolean = false
)

data class RtspDescribeOutcome(
    val template: RtspTemplate,
    val success: Boolean,
    val statusCode: Int,
    val statusText: String,
    val authenticatedUrl: String,
    val sanitizedUrl: String
)

/**
 * Penguji RTSP `DESCRIBE` (TCP) via WiFi lokal dengan dukungan Basic & Digest Authentication,
 * digunakan untuk fallback kamera non-ONVIF dan verifikasi template path umum.
 */
@Singleton
class RtspProbeClient @Inject constructor(
    private val udpTransport: UdpTransport
) {
    val commonTemplates: List<RtspTemplate> = listOf(
        RtspTemplate("Hikvision (Utama)", "/Streaming/Channels/101", isSubStream = false),
        RtspTemplate("Hikvision (Sub)", "/Streaming/Channels/102", isSubStream = true),
        RtspTemplate("Dahua (Utama)", "/cam/realmonitor?channel=1&subtype=0", isSubStream = false),
        RtspTemplate("Dahua (Sub)", "/cam/realmonitor?channel=1&subtype=1", isSubStream = true),
        RtspTemplate("Stream 1 (Utama)", "/stream1", isSubStream = false),
        RtspTemplate("Stream 2 (Sub)", "/stream2", isSubStream = true),
        RtspTemplate("H.264", "/h264", isSubStream = false)
    )

    suspend fun probeCommonTemplates(
        ip: String,
        port: Int,
        username: String,
        password: String
    ): List<RtspDescribeOutcome> = coroutineScope {
        val wifiNet = udpTransport.strictWifiNetwork() ?: udpTransport.activeWifiNetwork()
        commonTemplates.map { template ->
            async(Dispatchers.IO) {
                val sanitizedUrl = "rtsp://$ip:$port${template.path}"
                probeDescribe(
                    wifiNetwork = wifiNet,
                    template = template,
                    ip = ip,
                    port = port,
                    sanitizedUrl = sanitizedUrl,
                    username = username,
                    password = password
                )
            }
        }.awaitAll()
    }

    suspend fun probeSingleUrl(
        ip: String,
        port: Int,
        sanitizedUrl: String,
        username: String,
        password: String
    ): RtspDescribeOutcome = withContext(Dispatchers.IO) {
        val wifiNet = udpTransport.strictWifiNetwork() ?: udpTransport.activeWifiNetwork()
        probeDescribe(
            wifiNetwork = wifiNet,
            template = RtspTemplate(label = "Manual RTSP", path = sanitizedUrl),
            ip = ip,
            port = port,
            sanitizedUrl = sanitizedUrl,
            username = username,
            password = password
        )
    }

    private fun probeDescribe(
        wifiNetwork: Network?,
        template: RtspTemplate,
        ip: String,
        port: Int,
        sanitizedUrl: String,
        username: String,
        password: String
    ): RtspDescribeOutcome {
        val authenticatedUrl = OnvifProtocol.injectRtspCredentials(sanitizedUrl, username, password)
        return runCatching {
            val socket = createWifiSocket(wifiNetwork, ip, port, timeoutMs = 1500)
            socket.use { s ->
                val out = s.getOutputStream()
                val input = BufferedInputStream(s.getInputStream())

                val req1 = buildDescribeRequest(sanitizedUrl, cseq = 1, authHeader = null)
                out.write(req1.toByteArray(Charsets.US_ASCII))
                out.flush()

                val resp1 = readRtspHeaderBlock(input)
                val status1 = parseStatusCode(resp1)

                if (status1 == 200) {
                    return@runCatching RtspDescribeOutcome(
                        template = template,
                        success = true,
                        statusCode = 200,
                        statusText = "OK",
                        authenticatedUrl = authenticatedUrl,
                        sanitizedUrl = sanitizedUrl
                    )
                }

                if (status1 == 401 && username.isNotBlank()) {
                    val authChallenge = extractHeader(resp1, "WWW-Authenticate")
                    val authHeader = buildAuthHeader(
                        challenge = authChallenge,
                        method = "DESCRIBE",
                        uri = sanitizedUrl,
                        username = username,
                        password = password
                    )
                    if (authHeader != null) {
                        val req2 = buildDescribeRequest(sanitizedUrl, cseq = 2, authHeader = authHeader)
                        out.write(req2.toByteArray(Charsets.US_ASCII))
                        out.flush()

                        val resp2 = readRtspHeaderBlock(input)
                        val status2 = parseStatusCode(resp2)
                        return@runCatching RtspDescribeOutcome(
                            template = template,
                            success = (status2 == 200),
                            statusCode = status2,
                            statusText = if (status2 == 200) "OK" else "HTTP/RTSP $status2",
                            authenticatedUrl = authenticatedUrl,
                            sanitizedUrl = sanitizedUrl
                        )
                    }
                }

                RtspDescribeOutcome(
                    template = template,
                    success = false,
                    statusCode = status1,
                    statusText = "RTSP $status1",
                    authenticatedUrl = authenticatedUrl,
                    sanitizedUrl = sanitizedUrl
                )
            }
        }.getOrElse { err ->
            RtspDescribeOutcome(
                template = template,
                success = false,
                statusCode = -1,
                statusText = err.localizedMessage ?: "Timeout",
                authenticatedUrl = authenticatedUrl,
                sanitizedUrl = sanitizedUrl
            )
        }
    }

    private fun createWifiSocket(
        wifiNetwork: Network?,
        host: String,
        port: Int,
        timeoutMs: Int
    ): Socket {
        val socket = (wifiNetwork?.socketFactory?.createSocket() as? Socket) ?: Socket()
        socket.soTimeout = timeoutMs
        socket.connect(InetSocketAddress(host, port), timeoutMs)
        return socket
    }

    private fun buildDescribeRequest(
        uri: String,
        cseq: Int,
        authHeader: String?
    ): String = buildString {
        append("DESCRIBE $uri RTSP/1.0\r\n")
        append("CSeq: $cseq\r\n")
        append("User-Agent: IoTMasGumAi/1.0\r\n")
        append("Accept: application/sdp\r\n")
        if (!authHeader.isNullOrBlank()) {
            append("Authorization: $authHeader\r\n")
        }
        append("\r\n")
    }

    private fun readRtspHeaderBlock(input: BufferedInputStream): String {
        val bytes = ArrayList<Byte>(512)
        var prev3 = 0
        var prev2 = 0
        var prev1 = 0
        while (bytes.size < 8192) {
            val b = input.read()
            if (b == -1) break
            bytes.add(b.toByte())
            if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                break
            }
            prev3 = prev2
            prev2 = prev1
            prev1 = b
        }
        return String(bytes.toByteArray(), Charsets.ISO_8859_1)
    }

    private fun parseStatusCode(headerBlock: String): Int {
        val firstLine = headerBlock.lineSequence().firstOrNull().orEmpty()
        val match = Regex("""RTSP/\d\.\d\s+(\d{3})""", RegexOption.IGNORE_CASE).find(firstLine)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: -1
    }

    private fun extractHeader(headerBlock: String, name: String): String? {
        return headerBlock.lineSequence()
            .firstOrNull { it.startsWith("$name:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()
    }

    private fun buildAuthHeader(
        challenge: String?,
        method: String,
        uri: String,
        username: String,
        password: String
    ): String? {
        if (challenge.isNullOrBlank()) return null
        if (challenge.startsWith("Digest", ignoreCase = true)) {
            val realm = Regex("""realm="([^"]*)"""").find(challenge)?.groupValues?.getOrNull(1).orEmpty()
            val nonce = Regex("""nonce="([^"]*)"""").find(challenge)?.groupValues?.getOrNull(1).orEmpty()
            if (nonce.isBlank()) return null
            val ha1 = md5Hex("$username:$realm:$password")
            val ha2 = md5Hex("$method:$uri")
            val response = md5Hex("$ha1:$nonce:$ha2")
            return """Digest username="$username", realm="$realm", nonce="$nonce", uri="$uri", response="$response""""
        }
        if (challenge.startsWith("Basic", ignoreCase = true)) {
            val token = Base64.getEncoder().encodeToString("$username:$password".toByteArray(Charsets.UTF_8))
            return "Basic $token"
        }
        return null
    }

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
