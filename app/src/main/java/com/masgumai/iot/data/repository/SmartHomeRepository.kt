package com.masgumai.iot.data.repository

import com.masgumai.iot.core.driver.DriverRegistry
import com.masgumai.iot.core.model.AutomationRule
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.CommandHistoryEntry
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceState
import com.masgumai.iot.core.model.Room
import com.masgumai.iot.core.model.Scene
import com.masgumai.iot.data.local.AutomationRuleDao
import com.masgumai.iot.data.local.CommandHistoryDao
import com.masgumai.iot.data.local.DeviceDao
import com.masgumai.iot.data.local.ModelMappers.encodeState
import com.masgumai.iot.data.local.ModelMappers.toDomain
import com.masgumai.iot.data.local.ModelMappers.toEntity
import com.masgumai.iot.data.local.RoomDao
import com.masgumai.iot.data.local.SceneDao
import com.masgumai.iot.security.CredentialStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmartHomeRepository @Inject constructor(
    private val roomDao: RoomDao,
    private val deviceDao: DeviceDao,
    private val sceneDao: SceneDao,
    private val automationRuleDao: AutomationRuleDao,
    private val commandHistoryDao: CommandHistoryDao,
    private val driverRegistry: DriverRegistry,
    private val credentialStore: CredentialStore
) {
    val rooms: Flow<List<Room>> = roomDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val devices: Flow<List<Device>> = deviceDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val scenes: Flow<List<Scene>> = sceneDao.observeAllWithActions().map { list ->
        list.map { it.toDomain() }
    }

    val automationRules: Flow<List<AutomationRule>> = automationRuleDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val commandHistory: Flow<List<CommandHistoryEntry>> = commandHistoryDao.observeRecent().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun ensureDefaultRoomsIfEmpty() {
        if (roomDao.count() == 0) {
            roomDao.upsert(Room("room_living", "Ruang Tamu", "weekend", 0).toEntity())
            roomDao.upsert(Room("room_bedroom", "Kamar Tidur", "bed", 1).toEntity())
        }
    }

    suspend fun saveRoom(name: String, iconName: String = "meeting_room", existingId: String? = null) {
        val id = existingId ?: "room_${UUID.randomUUID().toString().take(8)}"
        val count = roomDao.count()
        roomDao.upsert(Room(id = id, name = name.trim(), iconName = iconName, sortOrder = count).toEntity())
    }

    suspend fun deleteRoom(roomId: String) {
        roomDao.deleteById(roomId)
    }

    suspend fun saveDevice(device: Device) {
        deviceDao.upsert(device.toEntity())
    }

    suspend fun updateDeviceDetails(
        device: Device,
        newName: String,
        newRoomId: String?,
        newAliases: List<String>,
        newMacAddress: String?
    ) {
        val updated = device.copy(
            name = newName.trim().ifBlank { device.name },
            roomId = newRoomId,
            aliases = newAliases.map { it.trim() }.filter { it.isNotBlank() },
            macAddress = newMacAddress?.trim()?.takeIf { it.isNotBlank() }
        )
        deviceDao.upsert(updated.toEntity())
    }

    suspend fun deleteDevice(deviceId: String) {
        deviceDao.deleteById(deviceId)
        credentialStore.removeDeviceSecrets(deviceId)
    }

    suspend fun updateDeviceState(deviceId: String, state: DeviceState) {
        deviceDao.updateStateJson(deviceId, encodeState(state))
    }

    fun requiresSecurityConfirmation(device: Device, command: Command): Boolean {
        val driver = driverRegistry.getDriver(device.driverId) ?: return false
        return driver.requiresSecurityConfirmation(command)
    }

    suspend fun executeCommand(
        device: Device,
        command: Command,
        source: String = "Layar"
    ): Result<Unit> {
        val driver = driverRegistry.getDriver(device.driverId)
            ?: return Result.failure(IllegalStateException("Driver ${device.driverId} tidak terdaftar"))

        val result = driver.execute(device, command)
        if (result.isSuccess) {
            val nextState = device.state.applyOptimistic(command).copy(isOnline = true)
            deviceDao.updateStateJson(device.id, encodeState(nextState))
        }

        if (command !is Command.RefreshState) {
            recordHistory(
                device = device,
                command = command,
                source = source,
                success = result.isSuccess,
                errorMessage = result.exceptionOrNull()?.localizedMessage
            )
        }
        return result
    }

    suspend fun recordHistory(
        device: Device,
        command: Command,
        source: String,
        success: Boolean,
        errorMessage: String? = null
    ) {
        commandHistoryDao.insertAndTrim(
            CommandHistoryEntry(
                id = "hist_${UUID.randomUUID().toString().take(12)}",
                timestampMillis = System.currentTimeMillis(),
                deviceId = device.id,
                deviceName = device.name,
                commandText = command.describeId(),
                source = source,
                success = success,
                errorMessage = errorMessage
            ).toEntity()
        )
    }

    suspend fun clearCommandHistory() {
        commandHistoryDao.clearAll()
    }

    suspend fun saveScene(scene: Scene) {
        sceneDao.saveSceneWithActions(
            scene = scene.toEntity(),
            actions = scene.actions.mapIndexed { index, action ->
                action.copy(orderIndex = index).toEntity(scene.id)
            }
        )
    }

    suspend fun deleteScene(sceneId: String) {
        sceneDao.deleteSceneById(sceneId)
    }

    suspend fun sceneRequiresSecurityConfirmation(scene: Scene): Boolean {
        val currentDevices = devices.first().associateBy { it.id }
        return scene.actions.any { action ->
            val device = currentDevices[action.deviceId] ?: return@any false
            requiresSecurityConfirmation(device, action.command)
        }
    }

    suspend fun executeScene(scene: Scene): Result<List<String>> {
        val currentDevices = devices.first().associateBy { it.id }
        val errors = mutableListOf<String>()

        scene.actions.sortedBy { it.orderIndex }.forEach { action ->
            val device = currentDevices[action.deviceId]
            if (device == null) {
                errors += "Perangkat tidak ditemukan"
            } else {
                executeCommand(device, action.command, source = "Skenario").onFailure { err ->
                    errors += "${device.name}: ${err.localizedMessage ?: "Gagal"}"
                }
            }
        }

        return if (errors.isEmpty()) {
            Result.success(emptyList())
        } else {
            Result.failure(IllegalStateException(errors.joinToString("\n")))
        }
    }

    suspend fun saveAutomationRule(rule: AutomationRule) {
        automationRuleDao.upsert(rule.toEntity())
    }

    suspend fun toggleAutomationRule(id: String, enabled: Boolean) {
        automationRuleDao.setEnabled(id, enabled)
    }

    suspend fun deleteAutomationRule(id: String) {
        automationRuleDao.deleteById(id)
    }
}
