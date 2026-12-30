package com.thedone.fieldteams.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val status: String,       // ASSIGNED, STARTED, COMPLETED
    val priority: String,     // LOW, NORMAL, HIGH
    val teamId: String,
    val teamName: String,
    val version: Long,
    val dueDate: String? = null, // v2 migration ile eklenir (v1'de yok)
)

@Entity(
    tableName = "task_notes",
    indices = [Index("taskId")]
)
data class TaskNoteEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val text: String,
    val authorId: String,
    val createdAtIso: String,
)

@Entity(
    tableName = "pending_operations",
    indices = [Index("taskId"), Index("ownerUserId"), Index("state")]
)
data class PendingOperationEntity(
    @PrimaryKey val operationId: String,
    val ownerUserId: String,
    val taskId: String,
    val type: String,            // CHANGE_STATUS, CHANGE_PRIORITY, ADD_NOTE
    val baseVersion: Long,
    val payloadJson: String,     // {"status":"STARTED"} | {"priority":"HIGH"} | {"text":"..."}
    val localValue: String,      // UI ve conflict ekranında kolay göstermek için
    val state: String,           // PENDING, SYNCING, CONFLICT, REJECTED, FAILED
    val reason: String? = null,  // rejected / conflict nedeni
    val serverVersion: Long? = null,
    val serverStatus: String? = null,
    val serverPriority: String? = null,
    val createdAtSeq: Long,       // Cihaz saatine bağımlı olmayan yerel sıra no
)

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey val key: String, // örn. "changes_cursor"
    val value: String,
)