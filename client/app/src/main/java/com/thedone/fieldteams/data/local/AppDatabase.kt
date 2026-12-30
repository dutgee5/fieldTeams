package com.thedone.fieldteams.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.thedone.fieldteams.data.local.dao.PendingOperationsDao
import com.thedone.fieldteams.data.local.dao.SyncMetadataDao
import com.thedone.fieldteams.data.local.dao.TaskDao
import com.thedone.fieldteams.data.local.entity.PendingOperationEntity
import com.thedone.fieldteams.data.local.entity.SyncMetadataEntity
import com.thedone.fieldteams.data.local.entity.TaskEntity
import com.thedone.fieldteams.data.local.entity.TaskNoteEntity

@Database(
    entities = [
        TaskEntity::class,
        TaskNoteEntity::class,
        PendingOperationEntity::class,
        SyncMetadataEntity::class
    ],
    version = 2, // v1 etiketi için 1 (dueDate yok), v2 etiketi için 2
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun pendingOperationDao(): PendingOperationsDao
    abstract fun syncMetadataDao(): SyncMetadataDao

    companion object {

        fun cursorKeyFor(userId: String): String = "changes_cursor_$userId"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN dueDate TEXT")
            }

        }
    }
}