package com.masgumai.iot.drivers.onvif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import java.util.Base64

class OnvifProtocolTest {

    @Test
    fun `buildWsDiscoveryProbe contains NetworkVideoTransmitter type`() {
        val xml = OnvifProtocol.buildWsDiscoveryProbe("uuid:1234").toString(Charsets.UTF_8)
        assertTrue(xml.contains("<d:Types>dn:NetworkVideoTransmitter</d:Types>"))
        assertTrue(xml.contains("uuid:1234"))
    }

    @Test
    fun `parseWsDiscoveryResponse extracts XAddrs name hardware and location`() {
        val sampleXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://www.w3.org/2003/05/soap-envelope"
                               xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery"
                               xmlns:dn="http://www.onvif.org/ver10/network/wsdl">
              <SOAP-ENV:Body>
                <d:ProbeMatches>
                  <d:ProbeMatch>
                    <d:Types>dn:NetworkVideoTransmitter</d:Types>
                    <d:Scopes>onvif://www.onvif.org/type/video_encoder onvif://www.onvif.org/name/Kamera%20Teras onvif://www.onvif.org/hardware/DS-2CD2043G2 onvif://www.onvif.org/location/Depan%20Rumah</d:Scopes>
                    <d:XAddrs>http://192.168.1.64:8000/onvif/device_service</d:XAddrs>
                  </d:ProbeMatch>
                </d:ProbeMatches>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()

        val match = OnvifProtocol.parseWsDiscoveryResponse("192.168.1.64", sampleXml)
        assertNotNull(match)
        assertEquals("192.168.1.64", match!!.resolvedIp)
        assertEquals(listOf("http://192.168.1.64:8000/onvif/device_service"), match.xAddrs)
        assertEquals("Kamera Teras", match.name)
        assertEquals("DS-2CD2043G2", match.hardware)
        assertEquals("Depan Rumah", match.location)
        assertEquals("Kamera Teras DS-2CD2043G2", match.displayName)
    }

    @Test
    fun `parseWsDiscoveryResponse ignores non-ONVIF packets`() {
        val randomXml = "<root><hello>world</hello></root>"
        assertNull(OnvifProtocol.parseWsDiscoveryResponse("192.168.1.20", randomXml))
    }

    @Test
    fun `buildUsernameTokenHeader computes exact OASIS SHA1 digest with clock offset`() {
        val nonce = "0123456789ABCDEF".toByteArray(Charsets.US_ASCII)
        val nowMillis = 1_700_000_000_000L // 2023-11-14T22:13:20Z
        val offsetMillis = 5_000L // kamera lebih cepat 5 detik -> 2023-11-14T22:13:25Z
        val expectedCreated = "2023-11-14T22:13:25Z"

        val sha1 = MessageDigest.getInstance("SHA-1").apply {
            update(nonce)
            update(expectedCreated.toByteArray(Charsets.UTF_8))
            update("rahasia123".toByteArray(Charsets.UTF_8))
        }.digest()
        val expectedDigest = Base64.getEncoder().encodeToString(sha1)
        val expectedNonceB64 = Base64.getEncoder().encodeToString(nonce)

        val header = OnvifProtocol.buildUsernameTokenHeader(
            username = "admin",
            password = "rahasia123",
            clockOffsetMillis = offsetMillis,
            nonceBytes = nonce,
            nowMillis = nowMillis
        )

        assertTrue(header.contains("<wsse:Username>admin</wsse:Username>"))
        assertTrue(header.contains(expectedDigest))
        assertTrue(header.contains(expectedNonceB64))
        assertTrue(header.contains("<wsu:Created>$expectedCreated</wsu:Created>"))
    }

    @Test
    fun `parseSystemDateAndTimeUtcMillis parses camera UTC time accurately`() {
        val xml = """
            <tds:GetSystemDateAndTimeResponse>
              <tds:SystemDateAndTime>
                <tt:UTCDateTime>
                  <tt:Time><tt:Hour>10</tt:Hour><tt:Minute>30</tt:Minute><tt:Second>0</tt:Second></tt:Time>
                  <tt:Date><tt:Year>2026</tt:Year><tt:Month>3</tt:Month><tt:Day>15</tt:Day></tt:Date>
                </tt:UTCDateTime>
              </tds:SystemDateAndTime>
            </tds:GetSystemDateAndTimeResponse>
        """.trimIndent()

        val utcMillis = OnvifProtocol.parseSystemDateAndTimeUtcMillis(xml)
        assertNotNull(utcMillis)
        assertEquals(1773570600000L, utcMillis)
    }

    @Test
    fun `parseMediaProfiles sorts main stream first and sub stream last`() {
        val xml = """
            <trt:GetProfilesResponse>
              <trt:Profiles token="sub_profile">
                <tt:Name>SubStream</tt:Name>
                <tt:VideoEncoderConfiguration>
                  <tt:Encoding>H264</tt:Encoding>
                  <tt:Resolution><tt:Width>640</tt:Width><tt:Height>480</tt:Height></tt:Resolution>
                </tt:VideoEncoderConfiguration>
              </trt:Profiles>
              <trt:Profiles token="main_profile">
                <tt:Name>MainStream</tt:Name>
                <tt:VideoEncoderConfiguration>
                  <tt:Encoding>H264</tt:Encoding>
                  <tt:Resolution><tt:Width>1920</tt:Width><tt:Height>1080</tt:Height></tt:Resolution>
                </tt:VideoEncoderConfiguration>
              </trt:Profiles>
            </trt:GetProfilesResponse>
        """.trimIndent()

        val profiles = OnvifProtocol.parseMediaProfiles(xml)
        assertEquals(2, profiles.size)
        assertEquals("main_profile", profiles.first().token)
        assertEquals("sub_profile", profiles.last().token)
    }

    @Test
    fun `credential injection stripping and masking never leak passwords`() {
        val rawUri = "rtsp://192.168.1.64:554/Streaming/Channels/101"
        val withCreds = OnvifProtocol.injectRtspCredentials(rawUri, "admin", "p@ss:123")
        assertTrue(withCreds.contains("@192.168.1.64:554/Streaming/Channels/101"))

        val stripped = OnvifProtocol.stripRtspCredentials(withCreds)
        assertEquals(rawUri, stripped)
        assertFalse(stripped.contains("admin"))
        assertFalse(stripped.contains("123"))

        val masked = OnvifProtocol.maskRtspPassword("Error pada rtsp://admin:supersecret@192.168.1.64/stream1")
        assertEquals("Error pada rtsp://admin:****@192.168.1.64/stream1", masked)
    }
}
