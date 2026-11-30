package com.masgumai.iot.drivers.gree

import org.junit.Assert.assertEquals
import org.junit.Test

class GreeProtocolV1Test {

    @Test
    fun `generic key encrypt and decrypt roundtrip succeeds`() {
        val protocol = GreeProtocolV1()
        val payload = """{"mac":"aabbcc112233","t":"bind","uid":0}"""
        val encrypted = protocol.encryptGeneric(payload)
        val decrypted = protocol.decryptGeneric(encrypted)
        assertEquals(payload, decrypted)
    }

    @Test
    fun `device key encrypt and decrypt roundtrip succeeds`() {
        val protocol = GreeProtocolV1()
        val deviceKey = "1234567890abcdef"
        val payload = """{"opt":["Pow","SetTem"],"p":[1,24],"t":"cmd"}"""
        val encrypted = protocol.encryptWithKey(payload, deviceKey)
        val decrypted = protocol.decryptWithKey(encrypted, deviceKey)
        assertEquals(payload, decrypted)
    }
}
