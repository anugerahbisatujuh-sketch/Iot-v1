package com.masgumai.iot.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class DeviceType(val labelId: String) {
    AC("AC"),
    TV("Smart TV"),
    LIGHT("Lampu"),
    FAN("Kipas Angin"),
    CAMERA("Kamera CCTV"),
    GATE("Gerbang"),
    DOOR_LOCK("Kunci Pintu"),
    VACUUM("Robot Pembersih"),
    SWITCH("Saklar"),
    SENSOR("Sensor"),
    CUSTOM("Perangkat Kustom")
}
