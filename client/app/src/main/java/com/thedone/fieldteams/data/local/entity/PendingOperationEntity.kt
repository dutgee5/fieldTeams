package com.thedone.fieldteams.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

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