package com.masgumai.iot.data.local

import com.masgumai.iot.core.model.AutomationRule
import com.masgumai.iot.core.model.AutomationTrigger
import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.CommandHistoryEntry
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceState
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.core.model.Room
import com.masgumai.iot.core.model.Scene
import com.masgumai.iot.core.model.SceneAction
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object ModelMappers {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun RoomEntity.toDomain(): Room = Room(
        id = id,
        name = name,
        iconName = iconName,
        sortOrder = sortOrder
    )

    fun Room.toEntity(): RoomEntity = RoomEntity(
        id = id,
        name = name,
        iconName = iconName,
        sortOrder = sortOrder
    )

    fun DeviceEntity.toDomain(): Device = Device(
        id = id,
        name = name,
        type = runCatching { DeviceType.valueOf(type) }.getOrDefault(DeviceType.CUSTOM),
        driverId = driverId,
        roomId = roomId,
        address = address,
        capabilities = runCatching { json.decodeFromString<List<Capability>>(capabilitiesJson) }.getOrDefault(emptyList()),
        state = runCatching { json.decodeFromString<DeviceState>(stateJson) }.getOrDefault(DeviceState()),
        aliases = runCatching { json.decodeFromString<List<String>>(aliasesJson) }.getOrDefault(emptyList()),
        macAddress = macAddress,
        metadata = runCatching { json.decodeFromString<Map<String, String>>(metadataJson) }.getOrDefault(emptyMap())
    )

    fun Device.toEntity(createdAt: Long = System.currentTimeMillis()): DeviceEntity = DeviceEntity(
        id = id,
        name = name,
        type = type.name,
        driverId = driverId,
        roomId = roomId,
        address = address,
        macAddress = macAddress,
        capabilitiesJson = json.encodeToString(capabilities),
        stateJson = json.encodeToString(state),
        aliasesJson = json.encodeToString(aliases),
        metadataJson = json.encodeToString(metadata),
        createdAt = createdAt
    )

    fun encodeState(state: DeviceState): String = json.encodeToString(state)

    fun encodeCapabilities(capabilities: List<Capability>): String = json.encodeToString(capabilities)

    fun encodeMetadata(metadata: Map<String, String>): String = json.encodeToString(metadata)

    fun SceneWithActions.toDomain(): Scene = Scene(
        id = scene.id,
        name = scene.name,
        iconName = scene.iconName,
        description = scene.description,
        actions = actions.sortedBy { it.orderIndex }.mapNotNull { action ->
            runCatching {
                SceneAction(
                    id = action.id,
                    deviceId = action.deviceId,
                    command = json.decodeFromString<Command>(action.commandJson),
                    orderIndex = action.orderIndex
                )
            }.getOrNull()
        },
        sortOrder = scene.sortOrder
    )

    fun Scene.toEntity(): SceneEntity = SceneEntity(
        id = id,
        name = name,
        iconName = iconName,
        description = description,
        sortOrder = sortOrder
    )

    fun SceneAction.toEntity(sceneId: String): SceneActionEntity = SceneActionEntity(
        id = id,
        sceneId = sceneId,
        deviceId = deviceId,
        commandJson = json.encodeToString(command),
        orderIndex = orderIndex
    )

    fun AutomationRuleEntity.toDomain(): AutomationRule = AutomationRule(
        id = id,
        name = name,
        isEnabled = isEnabled,
        trigger = runCatching { json.decodeFromString<AutomationTrigger>(triggerJson) }
            .getOrDefault(AutomationTrigger.Manual),
        targetSceneId = targetSceneId,
        createdAt = createdAt
    )

    fun AutomationRule.toEntity(): AutomationRuleEntity = AutomationRuleEntity(
        id = id,
        name = name,
        isEnabled = isEnabled,
        triggerJson = json.encodeToString(trigger),
        targetSceneId = targetSceneId,
        createdAt = createdAt
    )

    fun CommandHistoryEntity.toDomain(): CommandHistoryEntry = CommandHistoryEntry(
        id = id,
        timestampMillis = timestampMillis,
        deviceId = deviceId,
        deviceName = deviceName,
        commandText = commandText,
        source = source,
        success = success,
        errorMessage = errorMessage
    )

    fun CommandHistoryEntry.toEntity(): CommandHistoryEntity = CommandHistoryEntity(
        id = id,
        timestampMillis = timestampMillis,
        deviceId = deviceId,
        deviceName = deviceName,
        commandText = commandText,
        source = source,
        success = success,
        errorMessage = errorMessage
    )
}
