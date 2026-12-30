package com.thedone.fieldteams.data.repo

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.room.withTransaction
import com.thedone.fieldteams.data.local.AppDatabase
import com.thedone.fieldteams.data.local.entity.PendingOperationEntity
import com.thedone.fieldteams.data.local.entity.TaskEntity
import com.thedone.fieldteams.data.local.entity.TaskNoteEntity
import com.thedone.fieldteams.domain.model.ConflictInfo
import com.thedone.fieldteams.domain.model.OperationState
import com.thedone.fieldteams.domain.model.OperationType
import com.thedone.fieldteams.domain.model.Task
import com.thedone.fieldteams.domain.model.TaskNote
import com.thedone.fieldteams.domain.model.TaskPriority
import com.thedone.fieldteams.domain.model.TaskStatus
import com.thedone.fieldteams.domain.repository.TaskDetailData
import com.thedone.fieldteams.domain.repository.TaskRepository
import com.thedone.fieldteams.domain.repository.TaskWithSync
import com.thedone.fieldteams.domain.rules.SyncStatusResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Instant
import java.util.UUID

class TaskRepositoryImpl(
    private val db: AppDatabase,
) : TaskRepository {

    private val taskDao = db.taskDao()
    private val opDao = db.pendingOperationDao()


    override fun observeTeamTasks(
        userId: String,
        teamId: String,
    ): Flow<List<TaskWithSync>> =
        combine(
            taskDao.observeTasksByTeam(teamId),
            opDao.observeAllByOwner(userId)
        ) { tasks, ops ->
            val opsByTask = ops.groupBy { it.taskId }
            tasks.map { entity ->
                val states = opsByTask[entity.id]
                    .orEmpty()
                    .mapNotNull {
                        runCatching { OperationState.valueOf(it.state) }.getOrNull()
                    }
                TaskWithSync(
                    task = entity.toDomain(),
                    syncStatus = SyncStatusResolver.resolve(states)
                )
            }

        }

    override fun observeTaskDetail(
        userId: String,
        taskId: String,
    ): Flow<TaskDetailData?> = combine(
        taskDao.observeTaskById(taskId),
        taskDao.observeNotes(taskId),
        opDao.observeByTask(taskId, userId)
    ) { taskEntity, noteEntities, ops ->
        if (taskEntity == null) return@combine null

        val states = ops.mapNotNull { runCatching { OperationState.valueOf(it.state) }.getOrNull() }
        val latestRejection = ops.lastOrNull { it.state == OperationState.REJECTED.name }?.reason
        val activeConflict =
            ops.firstOrNull { it.state == OperationState.CONFLICT.name }?.toConflictInfo()

        TaskDetailData(
            task = taskEntity.toDomain(notes = noteEntities.map { it.toDomain() }),
            syncStatus = SyncStatusResolver.resolve(states),
            rejectionReason = latestRejection,
            activeConflict = activeConflict
        )
    }

    override suspend fun getTask(taskId: String): Task? =
        taskDao.getTaskById(taskId)?.toDomain()

    override fun observePendingCount(userId: String): Flow<Int> = opDao.observePendingCount(userId)

    override suspend fun getNoteCount(taskId: String): Int {
        TODO("Not yet implemented")
    }

    override suspend fun enqueueStatusChange(
        userId: String,
        taskId: String,
        newStatus: TaskStatus,
    ) = db.withTransaction {
        val task = taskDao.getTaskById(taskId) ?: return@withTransaction
        val nextSeq = opDao.getMaxSeq() + 1

        taskDao.updateStatus(taskId, newStatus.wireValue, task.version)
        opDao.insert(
            PendingOperationEntity(
                operationId = UUID.randomUUID().toString(),
                ownerUserId = userId,
                taskId = taskId,
                type = OperationType.CHANGE_STATUS.wireValue,
                baseVersion = task.version,
                payloadJson = """{"status":"${newStatus.wireValue}"}""",
                localValue = newStatus.wireValue,
                state = OperationState.PENDING.name,
                createdAtSeq = nextSeq
            )
        )
    }

    override suspend fun enqueuePriorityChange(
        userId: String,
        taskId: String,
        newPriority: TaskPriority,
    ) = db.withTransaction {
        val task = taskDao.getTaskById(taskId) ?: return@withTransaction
        val nextSeq = opDao.getMaxSeq() + 1

        taskDao.updatePriority(taskId, newPriority.wireValue, task.version)
        opDao.insert(
            PendingOperationEntity(
                operationId = UUID.randomUUID().toString(),
                ownerUserId = userId,
                taskId = taskId,
                type = OperationType.CHANGE_PRIORITY.wireValue,
                baseVersion = task.version,
                payloadJson = """{"priority":"${newPriority.wireValue}"}""",
                localValue = newPriority.wireValue,
                state = OperationState.PENDING.name,
                createdAtSeq = nextSeq
            )
        )
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override suspend fun enqueueAddNote(
        userId: String,
        taskId: String,
        text: String,
        authorId: String,
    ) = db.withTransaction {
        val task = taskDao.getTaskById(taskId) ?: return@withTransaction
        val nextSeq = opDao.getMaxSeq() + 1
        val opId = UUID.randomUUID().toString()
        val nowIso = Instant.now().toString()

        taskDao.insertNote(
            TaskNoteEntity(
                id = opId, // Aynı not tekrar eklenirse Room IGNORE eder
                taskId = taskId,
                text = text,
                authorId = authorId,
                createdAtIso = nowIso
            )
        )
        opDao.insert(
            PendingOperationEntity(
                operationId = opId,
                ownerUserId = userId,
                taskId = taskId,
                type = OperationType.ADD_NOTE.wireValue,
                baseVersion = task.version,
                payloadJson = """{"text":"${escapeJson(text)}"}""",
                localValue = text,
                state = OperationState.PENDING.name,
                createdAtSeq = nextSeq
            )
        )
    }

    override suspend fun acceptServerValue(conflict: ConflictInfo) = db.withTransaction {
        val existing = taskDao.getTaskById(conflict.taskId)
        if (existing != null) {
            taskDao.upsertTask(
                existing.copy(
                    status = conflict.serverStatus.wireValue,
                    priority = conflict.serverPriority.wireValue,
                    version = conflict.serverVersion
                )
            )
        }
        opDao.deleteById(conflict.operationId)
    }

    override suspend fun keepLocalValue(
        userId: String,
        conflict: ConflictInfo,
    ) = db.withTransaction {
        val existing = taskDao.getTaskById(conflict.taskId) ?: return@withTransaction
        val nextSeq = opDao.getMaxSeq() + 1

        opDao.deleteById(conflict.operationId)

        val updatedStatus = if (conflict.type == OperationType.CHANGE_STATUS) {
            conflict.localValue
        } else {
            conflict.serverStatus.wireValue
        }
        val updatedPriority = if (conflict.type == OperationType.CHANGE_PRIORITY) {
            conflict.localValue
        } else {
            conflict.serverPriority.wireValue
        }
        val payload = when (conflict.type) {
            OperationType.CHANGE_STATUS -> """{"status":"${conflict.localValue}"}"""
            OperationType.CHANGE_PRIORITY -> """{"priority":"${conflict.localValue}"}"""
            OperationType.ADD_NOTE -> """{"text":"${escapeJson(conflict.localValue)}"}"""
        }

        taskDao.upsertTask(
            existing.copy(
                status = updatedStatus,
                priority = updatedPriority,
                version = conflict.serverVersion
            )
        )
        opDao.insert(
            PendingOperationEntity(
                operationId = UUID.randomUUID().toString(),
                ownerUserId = userId,
                taskId = conflict.taskId,
                type = conflict.type.wireValue,
                baseVersion = conflict.serverVersion,
                payloadJson = payload,
                localValue = conflict.localValue,
                state = OperationState.PENDING.name,
                createdAtSeq = nextSeq
            )
        )
    }

    override suspend fun clearRejection(operationId: String) {
        opDao.deleteById(operationId)
    }

    private fun TaskEntity.toDomain(notes: List<TaskNote> = emptyList()) = Task(
        id = id,
        title = title,
        description = description,
        status = TaskStatus.fromWire(status) ?: TaskStatus.ASSIGNED,
        priority = TaskPriority.fromWire(priority) ?: TaskPriority.NORMAL,
        teamId = teamId,
        teamName = teamName,
        version = version,
        dueDate = dueDate,
        notes = notes
    )

    private fun TaskNoteEntity.toDomain() = TaskNote(
        id = id,
        taskId = taskId,
        text = text,
        authorId = authorId,
        createdAtIso = createdAtIso
    )

    private fun PendingOperationEntity.toConflictInfo(): ConflictInfo? {
        val opType = runCatching { OperationType.valueOf(type) }.getOrNull() ?: return null
        val sStatus = serverStatus?.let { TaskStatus.fromWire(it) } ?: return null
        val sPriority = serverPriority?.let { TaskPriority.fromWire(it) } ?: return null
        val sVersion = serverVersion ?: return null

        val sValue = when (opType) {
            OperationType.CHANGE_STATUS -> sStatus.wireValue
            OperationType.CHANGE_PRIORITY -> sPriority.wireValue
            OperationType.ADD_NOTE -> ""
        }
        return ConflictInfo(
            operationId = operationId,
            taskId = taskId,
            type = opType,
            localValue = localValue,
            serverValue = sValue,
            serverVersion = sVersion,
            serverStatus = sStatus,
            serverPriority = sPriority,
            reason = reason.orEmpty()
        )
    }

    private fun escapeJson(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")

}