package com.thedone.fieldteams.data.sync

import androidx.room.withTransaction
import com.thedone.fieldteams.data.local.AppDatabase
import com.thedone.fieldteams.data.local.entity.SyncMetadataEntity
import com.thedone.fieldteams.data.local.entity.TaskEntity
import com.thedone.fieldteams.data.local.entity.TaskNoteEntity
import com.thedone.fieldteams.data.remote.NoteDto
import com.thedone.fieldteams.data.remote.TaskDto
import com.thedone.fieldteams.domain.model.OperationState

class RoomSyncLocalStore(
    private val db: AppDatabase,
) : SyncLocalStore {

    private val taskDao = db.taskDao()
    private val opDao = db.pendingOperationDao()
    private val metaDao = db.syncMetadataDao()

    override suspend fun getReadyOperations(userId: String): List<LocalPendingOp> =
        opDao.getReadyToSync(userId).map {
            LocalPendingOp(
                operationId = it.operationId,
                taskId = it.taskId,
                type = it.type,
                baseVersion = it.baseVersion,
                payloadJson = it.payloadJson
            )
        }

    override suspend fun markOperationSyncing(operationIds: List<String>) {
        if (operationIds.isNotEmpty()) opDao.updateStates(operationIds, OperationState.SYNCING.name)
    }

    override suspend fun markOperationFailed(operationIds: List<String>) {
        if (operationIds.isNotEmpty()) opDao.updateStates(operationIds, OperationState.FAILED.name)
    }

    override suspend fun deleteOperation(operationId: String) {
        opDao.deleteById(operationId)
    }

    override suspend fun markOperationResult(
        operationId: String,
        state: OperationState,
        reason: String?,
        serverVersion: Long?,
        serverStatus: String?,
        serverPriority: String?,
    ) {
        opDao.markResult(
            operationId = operationId,
            state = state.name,
            reason = reason,
            serverVersion = serverVersion,
            serverStatus = serverStatus,
            serverPriority = serverPriority
        )
    }

    override suspend fun updateTaskSnapshot(
        id: String,
        version: Long,
        status: String,
        priority: String,
    ) {
        val existing = taskDao.getTaskById(id) ?: return
        taskDao.upsertTask(
            existing.copy(version = version, status = status, priority = priority)
        )
    }

    override suspend fun getCursor(userId: String): String? =
        metaDao.get(AppDatabase.cursorKeyFor(userId))


    override suspend fun saveCursor(userId: String, cursor: String) {
        metaDao.put(SyncMetadataEntity(AppDatabase.cursorKeyFor(userId), cursor))
    }

    override suspend fun saveChanges(
        tasks: List<TaskDto>,
        notes: List<NoteDto>,
    ) {
        db.withTransaction {
            if (tasks.isNotEmpty()) {
                taskDao.upsertTasks(
                    tasks.map {
                        TaskEntity(
                            id = it.id,
                            title = it.title,
                            description = it.description,
                            status = it.status,
                            priority = it.priority,
                            teamId = it.teamId,
                            teamName = it.teamName.ifBlank { it.teamId },
                            version = it.version,
                            dueDate = it.dueDate
                        )
                    }
                )
            }
            if (notes.isNotEmpty()) {
                taskDao.insertNotes(
                    notes.map {
                        TaskNoteEntity(
                            id = it.id,
                            taskId = it.taskId,
                            text = it.text,
                            authorId = it.authorId,
                            createdAtIso = it.createdAtIso
                        )
                    }
                )
            }
        }
    }
}
