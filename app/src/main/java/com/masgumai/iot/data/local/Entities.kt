package com.masgumai.iot.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "rooms")
data class RoomEntity(
    @PrimaryKey val id: String,
    val name: String,
    val iconName: String,
    val sortOrder: Int
)

@Entity(
    tableName = "devices",
    foreignKeys = [
        ForeignKey(
            entity = RoomEntity::class,
            parentColumns = ["id"],
            childColumns = ["roomId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("roomId")]
)
data class DeviceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val driverId: String,
    val roomId: String?,
    val address: String,
    val macAddress: String?,
    val capabilitiesJson: String,
    val stateJson: String,
    val aliasesJson: String,
    val metadataJson: String,
    val createdAt: Long
)

@Entity(tableName = "scenes")
data class SceneEntity(
    @PrimaryKey val id: String,
    val name: String,
    val iconName: String,
    val description: String,
    val sortOrder: Int
)

@Entity(
    tableName = "scene_actions",
    foreignKeys = [
        ForeignKey(
            entity = SceneEntity::class,
            parentColumns = ["id"],
            childColumns = ["sceneId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = DeviceEntity::class,
            parentColumns = ["id"],
            childColumns = ["deviceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sceneId"), Index("deviceId")]
)
data class SceneActionEntity(
    @PrimaryKey val id: String,
    val sceneId: String,
    val deviceId: String,
    val commandJson: String,
    val orderIndex: Int
)

@Entity(
    tableName = "automation_rules",
    foreignKeys = [
        ForeignKey(
            entity = SceneEntity::class,
            parentColumns = ["id"],
            childColumns = ["targetSceneId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("targetSceneId")]
)
data class AutomationRuleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isEnabled: Boolean,
    val triggerJson: String,
    val targetSceneId: String,
    val createdAt: Long
)

@Entity(
    tableName = "command_history",
    indices = [Index("timestampMillis")]
)
data class CommandHistoryEntity(
    @PrimaryKey val id: String,
    val timestampMillis: Long,
    val deviceId: String,
    val deviceName: String,
    val commandText: String,
    val source: String,
    val success: Boolean,
    val errorMessage: String?
)
