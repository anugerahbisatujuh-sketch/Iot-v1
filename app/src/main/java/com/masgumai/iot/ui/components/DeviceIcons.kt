package com.masgumai.iot.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Bed
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DevicesOther
import androidx.compose.material.icons.outlined.DoorSliding
import androidx.compose.material.icons.outlined.Garage
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.ToggleOn
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Weekend
import androidx.compose.material.icons.outlined.WindPower
import androidx.compose.ui.graphics.vector.ImageVector
import com.masgumai.iot.core.model.DeviceType

fun DeviceType.icon(): ImageVector = when (this) {
    DeviceType.AC -> Icons.Outlined.AcUnit
    DeviceType.TV -> Icons.Outlined.Tv
    DeviceType.LIGHT -> Icons.Outlined.Lightbulb
    DeviceType.FAN -> Icons.Outlined.WindPower
    DeviceType.CAMERA -> Icons.Outlined.Videocam
    DeviceType.GATE -> Icons.Outlined.DoorSliding
    DeviceType.DOOR_LOCK -> Icons.Outlined.Lock
    DeviceType.VACUUM -> Icons.Outlined.CleaningServices
    DeviceType.SWITCH -> Icons.Outlined.ToggleOn
    DeviceType.SENSOR -> Icons.Outlined.Sensors
    DeviceType.CUSTOM -> Icons.Outlined.DevicesOther
}

fun roomIconFor(iconName: String): ImageVector = when (iconName) {
    "weekend" -> Icons.Outlined.Weekend
    "bed" -> Icons.Outlined.Bed
    "kitchen" -> Icons.Outlined.Kitchen
    "garage" -> Icons.Outlined.Garage
    else -> Icons.Outlined.MeetingRoom
}
