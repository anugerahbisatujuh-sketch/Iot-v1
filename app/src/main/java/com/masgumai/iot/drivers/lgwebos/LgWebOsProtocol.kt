package com.masgumai.iot.drivers.lgwebos

import com.masgumai.iot.core.model.MediaAction
import com.masgumai.iot.core.model.RemoteKey
import com.masgumai.iot.core.model.TvApp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.json.JSONObject

/**
 * Helper protokol murni Kotlin untuk LG webOS (SSAP & Pointer Input Socket).
 *
 * Referensi format paket Pointer Input Socket & nama tombol merujuk pada:
 * - aiowebostv (Python library untuk LG webOS TV: `WebOsClient` & `KEY_MAP` / `netinput.pointer.sock`)
 * - lgtv2 (Node.js library untuk LG webOS TV: `getPointerInputSocket` & format `type:button\nname:...\n\n`)
 */
object LgWebOsProtocol {

    private val jsonParser = Json { ignoreUnknownKeys = true }

    val REQUIRED_PERMISSIONS: List<String> = listOf(
        "LAUNCH",
        "LAUNCH_WEBAPP",
        "APP_TO_APP",
        "CONTROL_AUDIO",
        "CONTROL_INPUT_MEDIA_PLAYBACK",
        "CONTROL_POWER",
        "READ_INSTALLED_APPS",
        "READ_RUNNING_APPS",
        "READ_CURRENT_CHANNEL",
        "READ_TV_CHANNEL_LIST",
        "READ_INPUT_DEVICE_LIST",
        "CONTROL_INPUT_TV",
        "CONTROL_MOUSE_AND_KEYBOARD",
        "CONTROL_INPUT_TEXT",
        "WRITE_NOTIFICATION_TOAST"
    )

    const val REPAIR_REQUIRED_MESSAGE =
        "TV perlu dipasangkan ulang untuk fitur remote. Terima permintaan di layar TV."

    fun buildRegistrationManifestJson(): String {
        return buildJsonObject {
            put("manifestVersion", 1)
            putJsonArray("permissions") {
                REQUIRED_PERMISSIONS.forEach { add(it) }
            }
        }.toString()
    }

    fun buildRegistrationManifest(): JSONObject {
        return JSONObject(buildRegistrationManifestJson())
    }

    /**
     * Format paket teks Pointer Input Socket LG webOS sesuai spesifikasi aiowebostv & lgtv2:
     * setiap perintah dipisahkan oleh baris baru ganda (`\n\n`).
     */
    fun formatPointerButton(key: RemoteKey): String {
        return "type:button\nname:${toLgButtonName(key)}\n\n"
    }

    fun formatPointerMove(dx: Int, dy: Int, down: Boolean = false): String {
        return "type:move\ndx:$dx\ndy:$dy\ndown:${if (down) 1 else 0}\n\n"
    }

    fun formatPointerClick(): String {
        return "type:click\n\n"
    }

    fun formatPointerScroll(dx: Int, dy: Int): String {
        return "type:scroll\ndx:$dx\ndy:$dy\n\n"
    }

    /**
     * Pemetaan RemoteKey ke nama tombol Pointer Input Socket LG webOS (aiowebostv / lgtv2).
     */
    fun toLgButtonName(key: RemoteKey): String = when (key) {
        RemoteKey.UP -> "UP"
        RemoteKey.DOWN -> "DOWN"
        RemoteKey.LEFT -> "LEFT"
        RemoteKey.RIGHT -> "RIGHT"
        RemoteKey.ENTER -> "ENTER"
        RemoteKey.BACK -> "BACK"
        RemoteKey.HOME -> "HOME"
        RemoteKey.MENU -> "MENU"
        RemoteKey.EXIT -> "EXIT"
        RemoteKey.INFO -> "INFO"
        RemoteKey.RED -> "RED"
        RemoteKey.GREEN -> "GREEN"
        RemoteKey.YELLOW -> "YELLOW"
        RemoteKey.BLUE -> "BLUE"
        RemoteKey.NUM_0 -> "0"
        RemoteKey.NUM_1 -> "1"
        RemoteKey.NUM_2 -> "2"
        RemoteKey.NUM_3 -> "3"
        RemoteKey.NUM_4 -> "4"
        RemoteKey.NUM_5 -> "5"
        RemoteKey.NUM_6 -> "6"
        RemoteKey.NUM_7 -> "7"
        RemoteKey.NUM_8 -> "8"
        RemoteKey.NUM_9 -> "9"
        RemoteKey.ASTERISK -> "ASTERISK"
        RemoteKey.DASH -> "DASH"
        RemoteKey.LIST -> "LIST"
        RemoteKey.CHANNEL_UP -> "CHANNELUP"
        RemoteKey.CHANNEL_DOWN -> "CHANNELDOWN"
        RemoteKey.VOLUME_UP -> "VOLUMEUP"
        RemoteKey.VOLUME_DOWN -> "VOLUMEDOWN"
        RemoteKey.MUTE -> "MUTE"
        RemoteKey.PLAY -> "PLAY"
        RemoteKey.PAUSE -> "PAUSE"
        RemoteKey.STOP -> "STOP"
        RemoteKey.REWIND -> "REWIND"
        RemoteKey.FASTFORWARD -> "FASTFORWARD"
    }

    fun mediaActionUri(action: MediaAction): String = when (action) {
        MediaAction.PLAY -> "ssap://media.controls/play"
        MediaAction.PAUSE -> "ssap://media.controls/pause"
        MediaAction.STOP -> "ssap://media.controls/stop"
        MediaAction.REWIND -> "ssap://media.controls/rewind"
        MediaAction.FASTFORWARD -> "ssap://media.controls/fastForward"
    }

    fun parseLaunchPoints(payload: JSONObject?): List<TvApp> {
        return parseLaunchPointsJson(payload?.toString())
    }

    fun parseLaunchPointsJson(payloadJson: String?): List<TvApp> {
        if (payloadJson.isNullOrBlank()) return emptyList()
        val root = runCatching { jsonParser.parseToJsonElement(payloadJson).jsonObject }.getOrNull()
            ?: return emptyList()
        val array = root["launchPoints"]?.jsonArray ?: return emptyList()
        val seenIds = mutableSetOf<String>()
        return buildList {
            for (element in array) {
                val obj = runCatching { element.jsonObject }.getOrNull() ?: continue
                val appId = obj["id"]?.jsonPrimitive?.content?.trim().orEmpty()
                val title = obj["title"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { appId }
                val icon = obj["icon"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                if (appId.isNotBlank() && seenIds.add(appId)) {
                    add(TvApp(id = appId, title = title, iconUrl = icon))
                }
            }
        }.sortedBy { it.title.lowercase() }
    }

    fun isPermissionOrPairingError(errorMessage: String?): Boolean {
        if (errorMessage.isNullOrBlank()) return false
        val lower = errorMessage.lowercase()
        return lower.contains("insufficient permissions") ||
            lower.contains("401") ||
            lower.contains("403") ||
            lower.contains("access denied") ||
            lower.contains("not paired") ||
            lower.contains("pairing rejected") ||
            lower.contains("permission") ||
            lower.contains("unauthorized")
    }
}
