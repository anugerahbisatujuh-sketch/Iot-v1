package com.masgumai.iot.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class SceneWithActions(
    @Embedded val scene: SceneEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "sceneId"
    )
    val actions: List<SceneActionEntity>
)

@Dao
interface RoomDao {
    @Query("SELECT * FROM rooms ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<RoomEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(room: RoomEntity)

    @Query("DELETE FROM rooms WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM rooms")
    suspend fun count(): Int
}

@Dao
interface DeviceDao {
    @Query("SELECT * FROM devices ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: DeviceEntity)

    @Query("UPDATE devices SET stateJson = :stateJson WHERE id = :id")
    suspend fun updateStateJson(id: String, stateJson: String)

    @Query("UPDATE devices SET capabilitiesJson = :capabilitiesJson WHERE id = :id")
    suspend fun updateCapabilitiesJson(id: String, capabilitiesJson: String)

    @Query("UPDATE devices SET address = :address, metadataJson = :metadataJson WHERE id = :id")
    suspend fun updateAddressAndMetadata(id: String, address: String, metadataJson: String)

    @Query("UPDATE devices SET roomId = :roomId WHERE id = :id")
    suspend fun updateRoom(id: String, roomId: String?)

    @Query("DELETE FROM devices WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SceneDao {
    @Transaction
    @Query("SELECT * FROM scenes ORDER BY sortOrder ASC, name ASC")
    fun observeAllWithActions(): Flow<List<SceneWithActions>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScene(scene: SceneEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActions(actions: List<SceneActionEntity>)

    @Query("DELETE FROM scene_actions WHERE sceneId = :sceneId")
    suspend fun deleteActionsForScene(sceneId: String)

    @Transaction
    suspend fun saveSceneWithActions(scene: SceneEntity, actions: List<SceneActionEntity>) {
        upsertScene(scene)
        deleteActionsForScene(scene.id)
        if (actions.isNotEmpty()) {
            upsertActions(actions)
        }
    }

    @Query("DELETE FROM scenes WHERE id = :sceneId")
    suspend fun deleteSceneById(sceneId: String)
}

@Dao
interface AutomationRuleDao {
    @Query("SELECT * FROM automation_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AutomationRuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: AutomationRuleEntity)

    @Query("UPDATE automation_rules SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM automation_rules WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CommandHistoryDao {
    @Query("SELECT * FROM command_history ORDER BY timestampMillis DESC LIMIT 500")
    fun observeRecent(): Flow<List<CommandHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: CommandHistoryEntity)

    @Query(
        "DELETE FROM command_history WHERE id NOT IN (SELECT id FROM command_history ORDER BY timestampMillis DESC LIMIT 500)"
    )
    suspend fun trimOldEntries()

    @Transaction
    suspend fun insertAndTrim(entry: CommandHistoryEntity) {
        insert(entry)
        trimOldEntries()
    }

    @Query("DELETE FROM command_history")
    suspend fun clearAll()
}
