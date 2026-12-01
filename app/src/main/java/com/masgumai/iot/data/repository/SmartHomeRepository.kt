package com.masgumai.iot.data.repository

import com.masgumai.iot.core.driver.DriverRegistry
import com.masgumai.iot.core.driver.PersistentRemoteDriver
import com.masgumai.iot.core.driver.RemoteSessionStatus
import com.masgumai.iot.core.model.AutomationRule
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.CommandHistoryEntry
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceState
import com.masgumai.iot.core.model.Room
import com.masgumai.iot.core.model.Scene
import com.masgumai.iot.core.model.TvApp
import com.masgumai.iot.data.local.AutomationRuleDao
import com.masgumai.iot.data.local.CommandHistoryDao
import com.masgumai.iot.data.local.DeviceDao
import com.masgumai.iot.data.local.ModelMappers.encodeCapabilities
import com.masgumai.iot.data.local.ModelMappers.encodeMetadata
import com.masgumai.iot.data.local.ModelMappers.encodeState
import com.masgumai.iot.data.local.ModelMappers.toDomain
import com.masgumai.iot.data.local.ModelMappers.toEntity
import com.masgumai.iot.data.local.RoomDao
import com.masgumai.iot.data.local.SceneDao
import com.masgumai.iot.drivers.gree.GreeDriver
import com.masgumai.iot.drivers.lgwebos.LgWebOsDriver
import com.masgumai.iot.drivers.onvif.OnvifCameraDriver
import com.masgumai.iot.drivers.onvif.OnvifProtocol
import com.masgumai.iot.security.CredentialStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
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
    private val credentialStore: CredentialStore,
    private val greeDriver: GreeDriver,
    private val lgWebOsDriver: LgWebOsDriver,
    private val onvifCameraDriver: OnvifCameraDriver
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

    val ipRecoveredNotifications: Flow<String> = merge(
        lgWebOsDriver.ipRecoveredEvents.map { event ->
            val existing = deviceDao.getById(event.deviceId)?.toDomain()
            if (existing != null && existing.address != event.newIp) {
                val nextMeta = existing.metadata + ("previous_ip" to event.oldIp)
                deviceDao.updateAddressAndMetadata(
                    id = existing.id,
                    address = event.newIp,
                    metadataJson = encodeMetadata(nextMeta)
                )
            }
            "IP TV berubah, sudah diperbarui"
        },
        greeDriver.ipRecoveredEvents.map { event ->
            val existing = deviceDao.getById(event.deviceId)?.toDomain()
            if (existing != null && existing.address != event.newIp) {
                val nextMeta = buildMap {
                    putAll(existing.metadata)
                    put("previous_ip", event.oldIp)
                    event.protocolVersion?.let { put(GreeDriver.META_PROTOCOL, it) }
                }
                deviceDao.updateAddressAndMetadata(
                    id = existing.id,
                    address = event.newIp,
                    metadataJson = encodeMetadata(nextMeta)
                )
            }
            "IP AC Gree berubah, sudah diperbarui"
        }
    )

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
        (driverRegistry.getDriver(deviceDao.getById(deviceId)?.driverId.orEmpty()) as? PersistentRemoteDriver)
            ?.closeRemoteSession(deviceId)
        deviceDao.deleteById(deviceId)
        credentialStore.removeDeviceSecrets(deviceId)
    }

    suspend fun updateDeviceState(deviceId: String, state: DeviceState) {
        deviceDao.updateStateJson(deviceId, encodeState(state))
        if (state.isOnline) {
            upgradeDeviceCapabilitiesIfNeeded(deviceId)
        }
    }

    suspend fun updateDeviceMetadata(
        deviceId: String,
        transform: (Map<String, String>) -> Map<String, String>
    ) {
        val existing = deviceDao.getById(deviceId)?.toDomain() ?: return
        val nextMeta = transform(existing.metadata)
        deviceDao.updateAddressAndMetadata(
            id = existing.id,
            address = existing.address,
            metadataJson = encodeMetadata(nextMeta)
        )
    }

    suspend fun upgradeDeviceCapabilitiesIfNeeded(deviceId: String) {
        val existing = deviceDao.getById(deviceId)?.toDomain() ?: return
        val driver = driverRegistry.getDriver(existing.driverId) ?: return
        val upgraded = driver.expectedCapabilities(existing) ?: return
        if (upgraded != existing.capabilities) {
            deviceDao.updateCapabilitiesJson(existing.id, encodeCapabilities(upgraded))
        }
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
            upgradeDeviceCapabilitiesIfNeeded(device.id)
        }

        val skipHistory = command is Command.RefreshState ||
            command is Command.PointerMove ||
            command is Command.PointerScroll
        if (!skipHistory) {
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

    fun observeRemoteSession(device: Device): Flow<RemoteSessionStatus> {
        val remoteDriver = driverRegistry.getDriver(device.driverId) as? PersistentRemoteDriver
            ?: return flowOf(RemoteSessionStatus.Idle)
        return remoteDriver.observeRemoteSession(device.id)
    }

    suspend fun openRemoteSession(device: Device) {
        upgradeDeviceCapabilitiesIfNeeded(device.id)
        val remoteDriver = driverRegistry.getDriver(device.driverId) as? PersistentRemoteDriver ?: return
        remoteDriver.openRemoteSession(device)
    }

    suspend fun closeRemoteSession(device: Device) {
        val remoteDriver = driverRegistry.getDriver(device.driverId) as? PersistentRemoteDriver ?: return
        remoteDriver.closeRemoteSession(device.id)
    }

    suspend fun fetchInstalledApps(device: Device): Result<List<TvApp>> {
        val remoteDriver = driverRegistry.getDriver(device.driverId) as? PersistentRemoteDriver
            ?: return Result.failure(UnsupportedOperationException("Driver tidak mendukung daftar aplikasi TV"))
        return remoteDriver.fetchInstalledApps(device)
    }

    suspend fun rePairRemote(device: Device): Result<Unit> {
        val remoteDriver = driverRegistry.getDriver(device.driverId) as? PersistentRemoteDriver
            ?: return Result.failure(UnsupportedOperationException("Driver tidak mendukung pairing ulang remote"))
        return remoteDriver.rePairRemote(device)
    }

    fun resolveCameraStreams(device: Device): Pair<String?, String?> {
        return onvifCameraDriver.resolveStreamUrls(device)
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
                commandText = OnvifProtocol.maskRtspPassword(command.describeId()),
                source = source,
                success = success,
                errorMessage = errorMessage?.let { OnvifProtocol.maskRtspPassword(it) }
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
