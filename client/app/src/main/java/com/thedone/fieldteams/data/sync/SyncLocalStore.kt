package com.thedone.fieldteams.data.sync

import com.thedone.fieldteams.data.remote.NoteDto
import com.thedone.fieldteams.data.remote.TaskDto
import com.thedone.fieldteams.domain.model.OperationState

data class LocalPendingOp(
    val operationId: String,
    val taskId: String,
    val type: String,
    val baseVersion: Long,
    val payloadJson: String
)

interface SyncLocalStore {
    suspend fun getReadyOperations(userId: String): List<LocalPendingOp>
    suspend fun markOperationSyncing(operationIds: List<String>)
    suspend fun markOperationFailed(operationIds: List<String>)
    suspend fun deleteOperation(operationId: String)
    suspend fun markOperationResult(
        operationId: String,
        state: OperationState,
        reason: String?,
        serverVersion: Long?,
        serverStatus: String?,
        serverPriority: String?
    )
    suspend fun updateTaskSnapshot(id: String, version: Long, status: String, priority: String)
    suspend fun getCursor(userId: String): String?
    suspend fun saveCursor(userId: String, cursor: String)
    suspend fun saveChanges(tasks: List<TaskDto>, notes: List<NoteDto>)
}

