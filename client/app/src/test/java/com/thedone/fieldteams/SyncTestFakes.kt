package com.thedone.fieldteams


import com.thedone.fieldteams.data.remote.*
import com.thedone.fieldteams.data.sync.LocalPendingOp
import com.thedone.fieldteams.data.sync.SyncLocalStore
import com.thedone.fieldteams.data.sync.SyncRemoteApi
import com.thedone.fieldteams.domain.model.OperationState
import com.thedone.fieldteams.domain.model.TaskPriority
import com.thedone.fieldteams.domain.model.TaskStatus
import com.thedone.fieldteams.domain.rules.RuleResult
import com.thedone.fieldteams.domain.rules.TaskRules
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException



enum class SimulatedFault { NONE, DROP_RESPONSE, FAIL_MID_BATCH }

class FakeSyncLocalStore : SyncLocalStore {
    val ops = linkedMapOf<String, LocalPendingOp>()
    val opStates = mutableMapOf<String, OperationState>()
    val opReasons = mutableMapOf<String, String?>()
    val tasks = mutableMapOf<String, TaskDto>()
    val notes = linkedMapOf<String, NoteDto>()
    private val cursors = mutableMapOf<String, String>()

    fun enqueue(op: LocalPendingOp) {
        ops[op.operationId] = op
        opStates[op.operationId] = OperationState.PENDING
    }

    override suspend fun getReadyOperations(userId: String): List<LocalPendingOp> =
        ops.values.filter {
            opStates[it.operationId] in setOf(OperationState.PENDING, OperationState.FAILED)
        }

    override suspend fun markOperationSyncing(operationIds: List<String>) {
        operationIds.forEach { opStates[it] = OperationState.SYNCING }
    }

    override suspend fun markOperationFailed(operationIds: List<String>) {
        operationIds.forEach { opStates[it] = OperationState.FAILED }
    }

    override suspend fun deleteOperation(operationId: String) {
        ops.remove(operationId)
        opStates.remove(operationId)
        opReasons.remove(operationId)
    }

    override suspend fun markOperationResult(
        operationId: String,
        state: OperationState,
        reason: String?,
        serverVersion: Long?,
        serverStatus: String?,
        serverPriority: String?
    ) {
        opStates[operationId] = state
        opReasons[operationId] = reason
    }

    override suspend fun updateTaskSnapshot(id: String, version: Long, status: String, priority: String) {
        val old = tasks[id] ?: return
        tasks[id] = old.copy(version = version, status = status, priority = priority)
    }

    override suspend fun getCursor(userId: String): String? = cursors[userId]
    override suspend fun saveCursor(userId: String, cursor: String) { cursors[userId] = cursor }

    override suspend fun saveChanges(tasks: List<TaskDto>, notes: List<NoteDto>) {
        tasks.forEach { this.tasks[it.id] = it }
        notes.forEach { this.notes.putIfAbsent(it.id, it) }
    }
}

class FakeSyncServer : SyncRemoteApi {
    val tasks = mutableMapOf<String, TaskDto>()
    val notes = linkedMapOf<String, NoteDto>()
    val appliedOpIds = mutableSetOf<String>()
    val appliedCountByOpId = mutableMapOf<String, Int>()
    val lastFieldVersion = mutableMapOf<Pair<String, String>, Long>() // (taskId, field) -> version
    var seq = 0L

    var fault: SimulatedFault = SimulatedFault.NONE
    var failAfterOperations: Int = 1

    fun seedTask(task: TaskDto) {
        tasks[task.id] = task
    }

    override suspend fun pushSync(request: SyncRequest): SyncResponse {
        val results = mutableListOf<SyncOperationResultDto>()
        request.operations.forEachIndexed { index, op ->
            if (fault == SimulatedFault.FAIL_MID_BATCH && index >= failAfterOperations) {
                fault = SimulatedFault.NONE
                throw IOException("Simulated 500 failMidBatch")
            }
            results += processOperation(op)
        }
        if (fault == SimulatedFault.DROP_RESPONSE) {
            fault = SimulatedFault.NONE
            throw IOException("Simulated dropResponse")
        }
        return SyncResponse(results)
    }

    private fun processOperation(op: SyncOperationDto): SyncOperationResultDto {
        val task = tasks[op.taskId]
            ?: return SyncOperationResultDto(op.operationId, "rejected", "Görev bulunamadı.")

        // Idempotency
//        if (op.operationId in appliedOpIds) {
//            return SyncOperationResultDto(op.operationId, "duplicate", task = task.toSnap())
//        }

        return when (op.type) {
            "ADD_NOTE" -> {
                val text = op.payload["text"]?.jsonPrimitive?.content.orEmpty()
                if (text.isBlank()) {
                    SyncOperationResultDto(op.operationId, "rejected", "Not boş olamaz.", task.toSnap())
                } else {
                    notes[op.operationId] = NoteDto(op.operationId, task.id, text, "u", "2026-12-31T00:00:00Z")
                    val next = task.copy(version = task.version + 1)
                    tasks[task.id] = next
                    recordApplied(op.operationId)
                    SyncOperationResultDto(op.operationId, "applied", task = next.toSnap())
                }
            }

            "CHANGE_STATUS" -> {
                val target = TaskStatus.fromWire(op.payload["status"]?.jsonPrimitive?.content.orEmpty())
                    ?: return SyncOperationResultDto(op.operationId, "rejected", "Geçersiz durum.", task.toSnap())
                val current = TaskStatus.fromWire(task.status) ?: TaskStatus.ASSIGNED
                val lastStatusVer = lastFieldVersion[task.id to "STATUS"] ?: 0L
                if (op.baseVersion < lastStatusVer) {
                    return SyncOperationResultDto(op.operationId, "conflict", "Durum başka cihazda değişti.", task.toSnap())
                }
                val noteCount = notes.values.count { it.taskId == task.id }
                val check = TaskRules.validateStatusChange(current, target, noteCount)
                if (check is RuleResult.Denied) {
                    SyncOperationResultDto(op.operationId, "rejected", check.reason, task.toSnap())
                } else {
                    val next = task.copy(status = target.wireValue, version = task.version + 1)
                    tasks[task.id] = next
                    lastFieldVersion[task.id to "STATUS"] = next.version
                    recordApplied(op.operationId)
                    SyncOperationResultDto(op.operationId, "applied", task = next.toSnap())
                }
            }

            "CHANGE_PRIORITY" -> {
                val target = TaskPriority.fromWire(op.payload["priority"]?.jsonPrimitive?.content.orEmpty())
                    ?: return SyncOperationResultDto(op.operationId, "rejected", "Geçersiz öncelik.", task.toSnap())
                val currentStatus = TaskStatus.fromWire(task.status) ?: TaskStatus.ASSIGNED
                val currentPriority = TaskPriority.fromWire(task.priority) ?: TaskPriority.NORMAL

                if (currentStatus == TaskStatus.COMPLETED) {
                    return SyncOperationResultDto(op.operationId, "rejected", "Tamamlanan görevin önceliği değiştirilemez.", task.toSnap())
                }
                val lastPrioVer = lastFieldVersion[task.id to "PRIORITY"] ?: 0L
                if (op.baseVersion < lastPrioVer) {
                    return SyncOperationResultDto(op.operationId, "conflict", "Öncelik başka cihazda değişti.", task.toSnap())
                }
                val check = TaskRules.validatePriorityChange(currentStatus, currentPriority, target)
                if (check is RuleResult.Denied) {
                    SyncOperationResultDto(op.operationId, "rejected", check.reason, task.toSnap())
                } else {
                    val next = task.copy(priority = target.wireValue, version = task.version + 1)
                    tasks[task.id] = next
                    lastFieldVersion[task.id to "PRIORITY"] = next.version
                    recordApplied(op.operationId)
                    SyncOperationResultDto(op.operationId, "applied", task = next.toSnap())
                }
            }

            else -> SyncOperationResultDto(op.operationId, "rejected", "Bilinmeyen işlem tipi.", task.toSnap())
        }
    }

    private fun recordApplied(opId: String) {
        appliedOpIds += opId
        appliedCountByOpId[opId] = (appliedCountByOpId[opId] ?: 0) + 1
    }

    override suspend fun fetchChanges(cursor: String?): ChangesResponse {
        seq++
        return ChangesResponse(
            tasks = tasks.values.toList(),
            notes = notes.values.toList(),
            nextCursor = seq.toString()
        )
    }

    private fun TaskDto.toSnap() = SyncTaskSnapshotDto(id, version, status, priority)
}