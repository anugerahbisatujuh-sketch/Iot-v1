package com.masgumai.iot.drivers.onvif

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Base64
import java.util.UUID

data class WsDiscoveryMatch(
    val resolvedIp: String,
    val xAddrs: List<String>,
    val scopes: List<String>,
    val name: String?,
    val hardware: String?,
    val location: String?
) {
    val displayName: String?
        get() = listOfNotNull(name?.takeIf { it.isNotBlank() }, hardware?.takeIf { it.isNotBlank() })
            .distinct()
            .joinToString(" ")
            .takeIf { it.isNotBlank() }
}

data class OnvifMediaProfile(
    val token: String,
    val name: String?,
    val encoding: String?,
    val width: Int?,
    val height: Int?
) {
    val pixelCount: Int get() = (width ?: 0) * (height ?: 0)
}

data class RtspStreamCandidate(
    val label: String,
    val mainUrl: String,
    val subUrl: String?,
    val sanitizedUrl: String
)

class RtspCandidateSelectionRequiredException(
    val candidates: List<RtspStreamCandidate>
) : IllegalStateException("Pilih salah satu stream RTSP yang berhasil diuji.")

/**
 * Helper protokol murni Kotlin untuk ONVIF (WS-Discovery, WS-Security UsernameToken Digest,
 * SOAP GetSystemDateAndTime / GetCapabilities / GetProfiles / GetStreamUri) dan sanitasi URL RTSP.
 */
object OnvifProtocol {

    const val WS_DISCOVERY_HOST = "239.255.255.250"
    const val WS_DISCOVERY_PORT = 3702
    const val FAIL_PAIRING_HELP_MESSAGE =
        "Aktifkan ONVIF/RTSP dan buat akun kamera di pengaturan kamera. Sebagian kamera murah hanya mendukung cloud dan tidak bisa dipakai."

    private val secureRandom = SecureRandom()

    fun buildWsDiscoveryProbe(messageId: String = "uuid:${UUID.randomUUID()}"): ByteArray {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <e:Envelope xmlns:e="http://www.w3.org/2003/05/soap-envelope"
                        xmlns:w="http://schemas.xmlsoap.org/ws/2004/08/addressing"
                        xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery"
                        xmlns:dn="http://www.onvif.org/ver10/network/wsdl">
              <e:Header>
                <w:MessageID>$messageId</w:MessageID>
                <w:To e:mustUnderstand="true">urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To>
                <w:Action e:mustUnderstand="true">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action>
              </e:Header>
              <e:Body>
                <d:Probe>
                  <d:Types>dn:NetworkVideoTransmitter</d:Types>
                </d:Probe>
              </e:Body>
            </e:Envelope>
        """.trimIndent()
        return xml.toByteArray(Charsets.UTF_8)
    }

    fun parseWsDiscoveryResponse(sourceIp: String, rawXml: String): WsDiscoveryMatch? {
        if (rawXml.isBlank()) return null
        val looksLikeDiscovery = rawXml.contains("ProbeMatch", ignoreCase = true) ||
            rawXml.contains("Hello", ignoreCase = true) ||
            rawXml.contains("XAddrs", ignoreCase = true)
        if (!looksLikeDiscovery) return null

        val typesText = extractTagValue(rawXml, "Types").orEmpty()
        val xAddrsRaw = extractTagValue(rawXml, "XAddrs").orEmpty()
        val scopesRaw = extractTagValue(rawXml, "Scopes").orEmpty()

        val xAddrs = xAddrsRaw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val scopes = scopesRaw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

        val isNvtOrOnvif = typesText.contains("NetworkVideoTransmitter", ignoreCase = true) ||
            scopes.any { it.contains("onvif.org", ignoreCase = true) } ||
            xAddrs.any { it.contains("onvif", ignoreCase = true) }
        if (!isNvtOrOnvif && xAddrs.isEmpty()) return null

        val name = extractScopeValue(scopes, "/name/")
        val hardware = extractScopeValue(scopes, "/hardware/")
        val location = extractScopeValue(scopes, "/location/")

        val ipFromXAddr = xAddrs.firstNotNullOfOrNull { addr ->
            runCatching { URI(addr).host?.takeIf { it.isNotBlank() } }.getOrNull()
        }
        val resolvedIp = ipFromXAddr ?: sourceIp
        if (resolvedIp.isBlank()) return null

        return WsDiscoveryMatch(
            resolvedIp = resolvedIp,
            xAddrs = xAddrs,
            scopes = scopes,
            name = name,
            hardware = hardware,
            location = location
        )
    }

    fun buildUsernameTokenHeader(
        username: String,
        password: String,
        clockOffsetMillis: Long = 0L,
        nonceBytes: ByteArray = ByteArray(16).also { secureRandom.nextBytes(it) },
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val createdUtc = DateTimeFormatter.ISO_INSTANT.format(
            Instant.ofEpochMilli(nowMillis + clockOffsetMillis).truncatedTo(ChronoUnit.SECONDS)
        )
        val createdBytes = createdUtc.toByteArray(Charsets.UTF_8)
        val passwordBytes = password.toByteArray(Charsets.UTF_8)

        val sha1 = MessageDigest.getInstance("SHA-1")
        sha1.update(nonceBytes)
        sha1.update(createdBytes)
        sha1.update(passwordBytes)
        val digestB64 = Base64.getEncoder().encodeToString(sha1.digest())
        val nonceB64 = Base64.getEncoder().encodeToString(nonceBytes)

        return """
            <wsse:Security SOAP-ENV:mustUnderstand="1"
                           xmlns:wsse="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-secext-1.0.xsd"
                           xmlns:wsu="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-utility-1.0.xsd">
              <wsse:UsernameToken>
                <wsse:Username>${escapeXml(username)}</wsse:Username>
                <wsse:Password Type="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-username-token-profile-1.0#PasswordDigest">$digestB64</wsse:Password>
                <wsse:Nonce EncodingType="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-soap-message-security-1.0#Base64Binary">$nonceB64</wsse:Nonce>
                <wsu:Created>$createdUtc</wsu:Created>
              </wsse:UsernameToken>
            </wsse:Security>
        """.trimIndent()
    }

    fun buildGetSystemDateAndTimeSoap(): String {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://www.w3.org/2003/05/soap-envelope"
                               xmlns:tds="http://www.onvif.org/ver10/device/wsdl">
              <SOAP-ENV:Body>
                <tds:GetSystemDateAndTime/>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
    }

    fun parseSystemDateAndTimeUtcMillis(xml: String): Long? {
        val utcBlock = extractTagValue(xml, "UTCDateTime") ?: return null
        val year = extractTagValue(utcBlock, "Year")?.toIntOrNull() ?: return null
        val month = extractTagValue(utcBlock, "Month")?.toIntOrNull() ?: return null
        val day = extractTagValue(utcBlock, "Day")?.toIntOrNull() ?: return null
        val hour = extractTagValue(utcBlock, "Hour")?.toIntOrNull() ?: return null
        val minute = extractTagValue(utcBlock, "Minute")?.toIntOrNull() ?: return null
        val second = extractTagValue(utcBlock, "Second")?.toIntOrNull() ?: return null

        return runCatching {
            ZonedDateTime.of(year, month, day, hour, minute, second, 0, ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        }.getOrNull()
    }

    fun buildGetCapabilitiesSoap(securityHeader: String?): String {
        val headerBlock = securityHeader?.takeIf { it.isNotBlank() }?.let {
            "<SOAP-ENV:Header>$it</SOAP-ENV:Header>"
        }.orEmpty()
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://www.w3.org/2003/05/soap-envelope"
                               xmlns:tds="http://www.onvif.org/ver10/device/wsdl">
              $headerBlock
              <SOAP-ENV:Body>
                <tds:GetCapabilities>
                  <tds:Category>Media</tds:Category>
                </tds:GetCapabilities>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
    }

    fun parseMediaXAddr(xml: String): String? {
        val mediaBlock = extractTagValue(xml, "Media") ?: return null
        return extractTagValue(mediaBlock, "XAddr")?.let(::unescapeXml)?.takeIf { it.isNotBlank() }
    }

    fun buildGetProfilesSoap(securityHeader: String?): String {
        val headerBlock = securityHeader?.takeIf { it.isNotBlank() }?.let {
            "<SOAP-ENV:Header>$it</SOAP-ENV:Header>"
        }.orEmpty()
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://www.w3.org/2003/05/soap-envelope"
                               xmlns:trt="http://www.onvif.org/ver10/media/wsdl">
              $headerBlock
              <SOAP-ENV:Body>
                <trt:GetProfiles/>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
    }

    fun parseMediaProfiles(xml: String): List<OnvifMediaProfile> {
        val profileRegex = Regex(
            """<(?:[\w-]+:)?Profiles\b([^>]*)>(.*?)</(?:[\w-]+:)?Profiles>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val tokenRegex = Regex("""\btoken\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

        return profileRegex.findAll(xml).mapNotNull { match ->
            val attrs = match.groupValues[1]
            val body = match.groupValues[2]
            val token = tokenRegex.find(attrs)?.groupValues?.getOrNull(1)?.trim()
                ?: return@mapNotNull null

            val name = extractTagValue(body, "Name")
            val videoConfig = extractTagValue(body, "VideoEncoderConfiguration") ?: body
            val encoding = extractTagValue(videoConfig, "Encoding")
            val width = extractTagValue(videoConfig, "Width")?.toIntOrNull()
            val height = extractTagValue(videoConfig, "Height")?.toIntOrNull()

            OnvifMediaProfile(
                token = token,
                name = name,
                encoding = encoding,
                width = width,
                height = height
            )
        }.toList().sortedByDescending { it.pixelCount }
    }

    fun buildGetStreamUriSoap(
        profileToken: String,
        securityHeader: String?,
        transportProtocol: String = "TCP"
    ): String {
        val headerBlock = securityHeader?.takeIf { it.isNotBlank() }?.let {
            "<SOAP-ENV:Header>$it</SOAP-ENV:Header>"
        }.orEmpty()
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://www.w3.org/2003/05/soap-envelope"
                               xmlns:trt="http://www.onvif.org/ver10/media/wsdl"
                               xmlns:tt="http://www.onvif.org/ver10/schema">
              $headerBlock
              <SOAP-ENV:Body>
                <trt:GetStreamUri>
                  <trt:StreamSetup>
                    <tt:Stream>RTP-Unicast</tt:Stream>
                    <tt:Transport>
                      <tt:Protocol>$transportProtocol</tt:Protocol>
                    </tt:Transport>
                  </trt:StreamSetup>
                  <trt:ProfileToken>${escapeXml(profileToken)}</trt:ProfileToken>
                </trt:GetStreamUri>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
    }

    fun parseStreamUri(xml: String): String? {
        return extractTagValue(xml, "Uri")?.let(::unescapeXml)?.trim()?.takeIf { it.isNotBlank() }
    }

    fun parseSoapFaultMessage(xml: String): String? {
        if (!xml.contains("Fault", ignoreCase = true)) return null
        return extractTagValue(xml, "Text")
            ?: extractTagValue(xml, "Reason")
            ?: extractTagValue(xml, "faultstring")
    }

    fun injectRtspCredentials(rtspUrl: String, username: String, password: String): String {
        val trimmed = rtspUrl.trim()
        if (!trimmed.startsWith("rtsp://", ignoreCase = true)) return trimmed
        if (username.isBlank()) return trimmed
        val afterScheme = trimmed.substringAfter("://")
        val authority = afterScheme.substringBefore("/")
        if (authority.contains("@")) return trimmed

        val encodedUser = urlEncodeUserInfo(username)
        val encodedPass = urlEncodeUserInfo(password)
        val creds = if (password.isNotEmpty()) "$encodedUser:$encodedPass@" else "$encodedUser@"
        return "rtsp://$creds$afterScheme"
    }

    fun stripRtspCredentials(rtspUrl: String): String {
        val trimmed = rtspUrl.trim()
        if (!trimmed.startsWith("rtsp://", ignoreCase = true)) return trimmed
        val afterScheme = trimmed.substringAfter("://")
        val slashIndex = afterScheme.indexOf('/')
        val authority = if (slashIndex >= 0) afterScheme.substring(0, slashIndex) else afterScheme
        val rest = if (slashIndex >= 0) afterScheme.substring(slashIndex) else ""
        val cleanAuthority = authority.substringAfterLast('@')
        return "rtsp://$cleanAuthority$rest"
    }

    fun maskRtspPassword(text: String): String {
        return Regex("""(rtsp://[^/:@\s]+:)([^@\s]+)(@)""", RegexOption.IGNORE_CASE)
            .replace(text, "$1****$3")
    }

    fun normalizeManualRtspUrl(
        ip: String,
        defaultPort: Int,
        pathOrUrl: String,
        username: String,
        password: String
    ): Pair<String, String> {
        val cleanInput = pathOrUrl.trim()
        val baseWithoutCreds = if (cleanInput.startsWith("rtsp://", ignoreCase = true)) {
            stripRtspCredentials(cleanInput)
        } else {
            val path = if (cleanInput.startsWith("/")) cleanInput else "/$cleanInput"
            "rtsp://$ip:$defaultPort$path"
        }
        val authenticated = injectRtspCredentials(baseWithoutCreds, username, password)
        return authenticated to baseWithoutCreds
    }

    fun extractHostAndPortFromRtsp(rtspUrl: String, defaultPort: Int = 554): Pair<String, Int>? {
        val stripped = stripRtspCredentials(rtspUrl)
        return runCatching {
            val uri = URI(stripped)
            val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
            val port = if (uri.port > 0) uri.port else defaultPort
            host to port
        }.getOrNull()
    }

    private fun extractScopeValue(scopes: List<String>, marker: String): String? {
        val raw = scopes.firstOrNull { it.contains(marker, ignoreCase = true) } ?: return null
        val afterMarker = raw.substringAfter(marker).trim()
        if (afterMarker.isBlank()) return null
        return runCatching {
            URLDecoder.decode(afterMarker.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(afterMarker)
    }

    private fun extractTagValue(xml: String, localTagName: String): String? {
        val regex = Regex(
            """<(?:[\w-]+:)?$localTagName\b[^>]*>(.*?)</(?:[\w-]+:)?$localTagName>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun urlEncodeUserInfo(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    private fun unescapeXml(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
    }
}
