package com.masgumai.iot.drivers.lgwebos

import com.masgumai.iot.core.model.RemoteKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LgWebOsProtocolTest {

    @Test
    fun `registration manifest includes all required remote permissions`() {
        val expected = listOf(
            "CONTROL_MOUSE_AND_KEYBOARD",
            "CONTROL_INPUT_TEXT",
            "READ_RUNNING_APPS",
            "READ_TV_CHANNEL_LIST",
            "WRITE_NOTIFICATION_TOAST"
        )
        expected.forEach { perm ->
            assertTrue("Missing permission $perm", LgWebOsProtocol.REQUIRED_PERMISSIONS.contains(perm))
        }
        val manifestJson = LgWebOsProtocol.buildRegistrationManifestJson()
        expected.forEach { perm ->
            assertTrue("Missing permission $perm in manifest JSON", manifestJson.contains(perm))
        }
    }

    @Test
    fun `pointer socket packets match aiowebostv and lgtv2 format`() {
        assertEquals(
            "type:button\nname:UP\n\n",
            LgWebOsProtocol.formatPointerButton(RemoteKey.UP)
        )
        assertEquals(
            "type:button\nname:ENTER\n\n",
            LgWebOsProtocol.formatPointerButton(RemoteKey.ENTER)
        )
        assertEquals(
            "type:move\ndx:10\ndy:5\ndown:0\n\n",
            LgWebOsProtocol.formatPointerMove(10, 5, down = false)
        )
        assertEquals(
            "type:click\n\n",
            LgWebOsProtocol.formatPointerClick()
        )
        assertEquals(
            "type:scroll\ndx:0\ndy:-10\n\n",
            LgWebOsProtocol.formatPointerScroll(0, -10)
        )
    }

    @Test
    fun `parseLaunchPointsJson returns sorted unique apps`() {
        val payloadJson = """
            {
              "launchPoints": [
                { "id": "youtube.leanback.v4", "title": "YouTube" },
                { "id": "netflix", "title": "Netflix" },
                { "id": "netflix", "title": "Netflix" }
              ]
            }
        """.trimIndent()
        val apps = LgWebOsProtocol.parseLaunchPointsJson(payloadJson)
        assertEquals(2, apps.size)
        assertEquals("Netflix", apps[0].title)
        assertEquals("YouTube", apps[1].title)
    }

    @Test
    fun `isPermissionOrPairingError detects insufficient permissions and auth failures`() {
        assertTrue(LgWebOsProtocol.isPermissionOrPairingError("401 insufficient permissions"))
        assertTrue(LgWebOsProtocol.isPermissionOrPairingError("403 access denied"))
        assertTrue(LgWebOsProtocol.isPermissionOrPairingError("Pairing rejected by TV"))
        assertFalse(LgWebOsProtocol.isPermissionOrPairingError("Socket timeout"))
    }
}
