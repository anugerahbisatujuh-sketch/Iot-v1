package com.masgumai.iot.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Room(
    val id: String,
    val name: String,
    val iconName: String = "living",
    val sortOrder: Int = 0
)

@Serializable
data class SceneAction(
    val id: String,
    val deviceId: String,
    val command: Command,
    val orderIndex: Int = 0
)

@Serializable
data class Scene(
    val id: String,
    val name: String,
    val iconName: String = "auto_awesome",
    val description: String = "",
    val actions: List<SceneAction> = emptyList(),
    val sortOrder: Int = 0
)

/**
 * Model dasar untuk fitur otomasi masa depan (jadwal waktu & pemicu status perangkat).
 */
@Serializable
sealed class AutomationTrigger {
    @Serializable
    @SerialName("schedule")
    data class Schedule(
        val hour: Int,
        val minute: Int,
        val daysOfWeek: Set<Int> // 1 = Senin .. 7 = Minggu
    ) : AutomationTrigger()

    @Serializable
    @SerialName("device_state")
    data class DeviceStateTrigger(
        val sourceDeviceId: String,
        val expectedKey: String,
        val expectedValue: String
    ) : AutomationTrigger()

    @Serializable
    @SerialName("manual")
    data object Manual : AutomationTrigger()
}

@Serializable
data class AutomationRule(
    val id: String,
    val name: String,
    val isEnabled: Boolean = false,
    val trigger: AutomationTrigger,
    val targetSceneId: String,
    val createdAt: Long = System.currentTimeMillis()
)
