package com.masgumai.iot.drivers.gree

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.AEADBadTagException

class GreeProtocolV2AndCodecTest {

    private val v1 = GreeProtocolV1()
    private val v2 = GreeProtocolV2()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun `v2 gcm generic key roundtrip separates pack and 16-byte tag`() {
        val payload = """{"mac":"f4911eabcdef","t":"bind","uid":0}"""
        val encrypted = v2.encryptGenericPacket(payload)

        assertNotNull(encrypted.tag)
        val tagBytes = Base64.getDecoder().decode(encrypted.tag)
        assertEquals(16, tagBytes.size)
        assertEquals("{yxAHAY_Lm6pbC/<", GreeProtocolV2.GENERIC_KEY)
        assertEquals("qualcomm-test", GreeProtocolV2.GCM_AAD_TEXT)
        assertArrayEquals(
            byteArrayOf(0x54, 0x40, 0x78, 0x44, 0x49, 0x67, 0x5a, 0x51, 0x6c, 0x5e, 0x63, 0x13),
            GreeProtocolV2.GCM_NONCE
        )

        val decrypted = v2.decryptGenericPacket(encrypted.pack, encrypted.tag)
        assertEquals(payload, decrypted)
    }

    @Test
    fun `v2 gcm device key roundtrip succeeds and rejects tampered tag`() {
        val deviceKey = "abcdef0123456789"
        val payload = """{"opt":["Pow","SetTem","Lig","Tur","Quiet","SwUpDn"],"p":[1,24,1,0,1,4],"t":"cmd"}"""
        val encrypted = v2.encryptWithKeyPacket(payload, deviceKey)

        val decrypted = v2.decryptWithKeyPacket(encrypted.pack, deviceKey, encrypted.tag)
        assertEquals(payload, decrypted)

        // Tampering tag must fail authentication
        val badTagBytes = Base64.getDecoder().decode(encrypted.tag)
        badTagBytes[0] = (badTagBytes[0].toInt() xor 0xFF).toByte()
        val badTag = Base64.getEncoder().encodeToString(badTagBytes)

        var threw = false
        try {
            v2.decryptWithKeyPacket(encrypted.pack, deviceKey, badTag)
        } catch (_: AEADBadTagException) {
            threw = true
        }
        assertTrue("GCM decryption should fail with tampered tag", threw)
    }

    @Test
    fun `lenient base64 decoder handles missing, extra, whitespace, and non-canonical padding bits`() {
        val original = "HaloGree!".toByteArray(StandardCharsets.UTF_8) // 9 bytes -> 12 chars
        assertArrayEquals(original, GreeBase64.decodeLenient("SGFsb0dyZWUh"))

        // 5 bytes ("Hello") -> canonical "SGVsbG8="
        val hello = "Hello".toByteArray(StandardCharsets.UTF_8)
        // Missing '=' padding
        assertArrayEquals(hello, GreeBase64.decodeLenient("SGVsbG8"))
        // Extra '=' padding + newlines/spaces
        assertArrayEquals(hello, GreeBase64.decodeLenient(" SGVs\nbG8=== \r\n"))
        // Non-canonical unused low padding bits in final Base64 char ('9' instead of '8' sets low unused bits)
        assertArrayEquals(hello, GreeBase64.decodeLenient("SGVsbG9="))

        // End-to-end V2 decryption with unpadded/whitespace pack & tag
        val payload = """{"t":"dev","mac":"112233445566","ver":"V2.1.0"}"""
        val enc = v2.encryptGenericPacket(payload)
        val unpaddedPack = enc.pack.trimEnd('=') + "\n"
        val extraPaddedTag = enc.tag!!.trimEnd('=') + "==="
        assertEquals(payload, v2.decryptGenericPacket(unpaddedPack, extraPaddedTag))
    }

    @Test
    fun `scan response auto-detection distinguishes V1 and V2 and surfaces decryption failures`() {
        val scanPlainV2 = """{"t":"dev","cid":"aabbccddeeff","mac":"aabbccddeeff","brand":"gree","model":"gree","name":"AC Ruang Tamu","ver":"V2.3.1"}"""
        val encV2 = v2.encryptGenericPacket(scanPlainV2)
        val scanRespV2 = """{"t":"pack","i":1,"uid":0,"cid":"aabbccddeeff","tcid":"","pack":"${encV2.pack}","tag":"${encV2.tag}"}"""

        val resV2 = GreeProtocolCodec.decodeScanResponse(scanRespV2, GreeProtocolMode.AUTO, v1, v2)
        assertTrue(resV2 is GreeScanDecodeResult.Success)
        resV2 as GreeScanDecodeResult.Success
        assertEquals(GreeProtocolVersion.V2, resV2.version)
        assertEquals("aabbccddeeff", resV2.mac)
        assertEquals("AC Ruang Tamu", resV2.name)
        assertEquals("V2.3.1", resV2.firmwareVer)

        val scanPlainV1 = """{"t":"dev","cid":"112233445566","mac":"112233445566","brand":"gree","model":"Gree","name":"AC Kamar","ver":"V1.1.4"}"""
        val packV1 = v1.encryptGeneric(scanPlainV1)
        val scanRespV1 = """{"t":"pack","i":1,"uid":0,"cid":"112233445566","tcid":"","pack":"$packV1"}"""

        val resV1 = GreeProtocolCodec.decodeScanResponse(scanRespV1, GreeProtocolMode.AUTO, v1, v2)
        assertTrue(resV1 is GreeScanDecodeResult.Success)
        resV1 as GreeScanDecodeResult.Success
        assertEquals(GreeProtocolVersion.V1, resV1.version)
        assertEquals("112233445566", resV1.mac)
        assertEquals("V1.1.4", resV1.firmwareVer)

        // Undecryptable packet must return DecryptionFailed instead of null
        val corruptScan = """{"t":"pack","i":1,"cid":"deadbeef0001","pack":"AAAA","tag":"BBBB"}"""
        val resFail = GreeProtocolCodec.decodeScanResponse(corruptScan, GreeProtocolMode.AUTO, v1, v2)
        assertTrue(resFail is GreeScanDecodeResult.DecryptionFailed)
        resFail as GreeScanDecodeResult.DecryptionFailed
        assertTrue(resFail.hasTag)
        assertEquals("deadbeef0001", resFail.cid)
    }

    @Test
    fun `bind message formation for V1 and V2 matches greeclimate structure`() {
        val mac = "aabbcc112233"

        // V1 Bind
        val bindV1Json = GreeProtocolCodec.buildBindMessageJson(mac, v1)
        val envV1 = json.parseToJsonElement(bindV1Json).jsonObject
        assertEquals("app", envV1["cid"]?.jsonPrimitive?.contentOrNull)
        assertEquals(1, envV1["i"]?.jsonPrimitive?.intOrNull)
        assertEquals("pack", envV1["t"]?.jsonPrimitive?.contentOrNull)
        assertEquals(0, envV1["uid"]?.jsonPrimitive?.intOrNull)
        assertEquals(mac, envV1["tcid"]?.jsonPrimitive?.contentOrNull)
        assertNull(envV1["tag"])

        val innerV1 = json.parseToJsonElement(
            v1.decryptGeneric(envV1["pack"]!!.jsonPrimitive.content)
        ).jsonObject
        assertEquals(mac, innerV1["mac"]?.jsonPrimitive?.contentOrNull)
        assertEquals("bind", innerV1["t"]?.jsonPrimitive?.contentOrNull)
        assertEquals(0, innerV1["uid"]?.jsonPrimitive?.intOrNull)

        // V2 Bind
        val bindV2Json = GreeProtocolCodec.buildBindMessageJson(mac, v2)
        val envV2 = json.parseToJsonElement(bindV2Json).jsonObject
        assertEquals("app", envV2["cid"]?.jsonPrimitive?.contentOrNull)
        assertEquals(1, envV2["i"]?.jsonPrimitive?.intOrNull)
        assertEquals("pack", envV2["t"]?.jsonPrimitive?.contentOrNull)
        assertEquals(0, envV2["uid"]?.jsonPrimitive?.intOrNull)
        assertEquals(mac, envV2["tcid"]?.jsonPrimitive?.contentOrNull)
        assertNotNull(envV2["tag"])

        val innerV2 = json.parseToJsonElement(
            v2.decryptGenericPacket(
                pack = envV2["pack"]!!.jsonPrimitive.content,
                tag = envV2["tag"]!!.jsonPrimitive.content
            )
        ).jsonObject
        assertEquals(mac, innerV2["mac"]?.jsonPrimitive?.contentOrNull)
        assertEquals("bind", innerV2["t"]?.jsonPrimitive?.contentOrNull)
        assertEquals(0, innerV2["uid"]?.jsonPrimitive?.intOrNull)
    }

    @Test
    fun `status parsing handles optional Gree fields and safe report hides secrets`() {
        val statusPayload = json.parseToJsonElement(
            """{"t":"dat","mac":"aabbcc112233","cols":["Pow","SetTem","Lig","Tur","Quiet","SwUpDn"],"dat":[1,23,1,0,1,4]}"""
        ).jsonObject
        val values = GreeProtocolCodec.parseColsAndDat(statusPayload)
        assertEquals(1, values["Pow"])
        assertEquals(23, values["SetTem"])
        assertEquals(1, values["Lig"])
        assertEquals(0, values["Tur"])
        assertEquals(1, values["Quiet"])
        assertEquals(4, values["SwUpDn"])

        val report = GreeDiagnosticsReportFormatter.buildSafeReport(
            GreeDiagnosticsState(
                detectedIp = "192.168.1.45",
                detectedMac = "aabbcc112233",
                detectedVer = "V2.1.0",
                detectedProtocol = GreeProtocolVersion.V2.displayLabel,
                steps = GreeDiagnosticsReportFormatter.initialSteps().map {
                    it.copy(status = DiagnosticStepStatus.PASS, detail = "OK")
                }
            )
        )
        assertTrue(report.contains("192.168.1.45"))
        assertTrue(report.contains("aabbcc112233"))
        assertTrue(report.contains("V2.1.0"))
        assertTrue(report.contains("V2 (AES-128-GCM)"))
        assertFalse(report.contains(GreeProtocolV2.GENERIC_KEY))
        assertFalse(report.contains(GreeProtocolV1.GENERIC_KEY))
    }
}
