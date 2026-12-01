package com.masgumai.iot.transport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SsdpParserTest {

    @Test
    fun `buildMSearchPayload formats valid SSDP request`() {
        val text = SsdpParser.buildMSearchPayload(SsdpParser.LG_WEBOS_ST, mxSeconds = 2)
            .toString(Charsets.UTF_8)
        assertTrue(text.startsWith("M-SEARCH * HTTP/1.1\r\n"))
        assertTrue(text.contains("HOST: 239.255.255.250:1900\r\n"))
        assertTrue(text.contains("MAN: \"ssdp:discover\"\r\n"))
        assertTrue(text.contains("ST: urn:lge-com:service:webos-second-screen:1\r\n"))
    }

    @Test
    fun `parseSsdpResponse recognizes LG webOS TV and extracts UUID`() {
        val raw = """
            HTTP/1.1 200 OK
            CACHE-CONTROL: max-age=1800
            LOCATION: http://192.168.1.45:1994/
            SERVER: Linux/3.10 UPnP/1.0 LGE WebOS TV LGE_DLNA_SDK/1.6.0
            ST: urn:lge-com:service:webos-second-screen:1
            USN: uuid:12345678-9abc-def0-1234-abcdef123456::urn:lge-com:service:webos-second-screen:1
        """.trimIndent()

        val parsed = SsdpParser.parseSsdpResponse("192.168.1.45", raw)
        assertNotNull(parsed)
        assertEquals(SsdpTvVendor.LG_WEBOS, parsed!!.vendor)
        assertEquals("192.168.1.45", parsed.sourceIp)
        assertEquals("12345678-9abc-def0-1234-abcdef123456", parsed.uuid)
        assertEquals("http://192.168.1.45:1994/", parsed.location)
    }

    @Test
    fun `parseSsdpResponse classifies Samsung and Roku as unsupported vendors`() {
        val samsungRaw = """
            HTTP/1.1 200 OK
            LOCATION: http://192.168.1.77:9197/dmr
            SERVER: Linux/4.1 UPnP/1.0 Samsung/1.0
            ST: urn:samsung.com:device:RemoteControlReceiver:1
            USN: uuid:aa11bb22-cc33::urn:samsung.com:device:RemoteControlReceiver:1
        """.trimIndent()

        val samsung = SsdpParser.parseSsdpResponse("192.168.1.77", samsungRaw)
        assertNotNull(samsung)
        assertEquals(SsdpTvVendor.SAMSUNG, samsung!!.vendor)

        val rokuRaw = """
            HTTP/1.1 200 OK
            LOCATION: http://192.168.1.88:8060/
            SERVER: Roku UPnP/1.0 MiniUPnPd/1.4
            ST: roku:ecp
            USN: uuid:roku:ecp:YN00ABCD1234
        """.trimIndent()

        val roku = SsdpParser.parseSsdpResponse("192.168.1.88", rokuRaw)
        assertNotNull(roku)
        assertEquals(SsdpTvVendor.ROKU, roku!!.vendor)
    }

    @Test
    fun `parseSsdpResponse ignores non-TV gateway packets`() {
        val routerRaw = """
            HTTP/1.1 200 OK
            LOCATION: http://192.168.1.1:5000/rootDesc.xml
            SERVER: OpenWRT/23.05 UPnP/1.1 MiniUPnPd/2.3
            ST: urn:schemas-upnp-org:device:InternetGatewayDevice:1
            USN: uuid:router-0001
        """.trimIndent()

        assertNull(SsdpParser.parseSsdpResponse("192.168.1.1", routerRaw))
    }

    @Test
    fun `parseDeviceXml extracts friendlyName modelName macAddress and UDN UUID`() {
        val xml = """
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <device>
                <friendlyName>[LG] webOS TV OLED55C2PSA</friendlyName>
                <manufacturer>LG Electronics</manufacturer>
                <modelName>OLED55C2PSA</modelName>
                <macAddress>AA:BB:CC:DD:EE:FF</macAddress>
                <UDN>uuid:550e8400-e29b-41d4-a716-446655440000</UDN>
              </device>
            </root>
        """.trimIndent()

        val details = SsdpParser.parseDeviceXml(xml)
        assertEquals("[LG] webOS TV OLED55C2PSA", details.friendlyName)
        assertEquals("OLED55C2PSA", details.modelName)
        assertEquals("LG Electronics", details.manufacturer)
        assertEquals("AA:BB:CC:DD:EE:FF", details.macAddress)
        assertEquals("550e8400-e29b-41d4-a716-446655440000", details.udnUuid)
    }
}
