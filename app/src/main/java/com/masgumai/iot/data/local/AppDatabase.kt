package com.masgumai.iot.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RoomEntity::class,
        DeviceEntity::class,
        SceneEntity::class,
        SceneActionEntity::class,
        AutomationRuleEntity::class,
        CommandHistoryEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun roomDao(): RoomDao
    abstract fun deviceDao(): DeviceDao
    abstract fun sceneDao(): SceneDao
    abstract fun automationRuleDao(): AutomationRuleDao
    abstract fun commandHistoryDao(): CommandHistoryDao

    companion object {
        /**
         * Migrasi eksplisit dari versi 1 ke 2 untuk menambahkan tabel command_history
         * tanpa menghapus perangkat atau ruangan yang sudah dipairing.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `command_history` (
                        `id` TEXT NOT NULL,
                        `timestampMillis` INTEGER NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        `deviceName` TEXT NOT NULL,
                        `commandText` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `success` INTEGER NOT NULL,
                        `errorMessage` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_command_history_timestampMillis` ON `command_history` (`timestampMillis`)"
                )
            }
        }
    }
}
