package com.example.sync

import kotlinx.serialization.json.JsonPrimitive
import java.util.UUID

enum class TaskStatus(val order: Int) {
    ASSIGNED(0),
    STARTED(1),
    COMPLETED(2);

    fun canTransitionTo(next: TaskStatus): Boolean = next.order == this.order + 1
}

enum class TaskPriority { LOW, NORMAL, HIGH }

interface SyncStore {
    suspend fun findProcessedOperation(operationId: String): SyncOperationResultDto?
    suspend fun saveProcessedOperation(
        operationId: String,
        userId: UUID?,
        deviceId: String,
        result: SyncOperationResultDto
    )

    suspend fun getTask(taskId: String): TaskDto?
    suspend fun hasAnyNote(taskId: String): Boolean
    suspend fun updateTask(task: TaskDto): TaskDto
    suspend fun addNote(taskId: String, text: String): NoteDto

    suspend fun getChanges(cursor: Long?): ChangesResponse
}

class SyncService(private val store: SyncStore) {

    suspend fun getChanges(cursorParam: String?): ChangesResponse {
        val cursor = cursorParam?.toLongOrNull()
        return store.getChanges(cursor)
    }

    suspend fun applyBatch(request: SyncRequest, userId: UUID? = null): SyncResponse {
        val results = mutableListOf<SyncOperationResultDto>()

        var appliedOrProcessedCount = 0

        for (op in request.operations) {
            val existing = store.findProcessedOperation(op.operationId)
            if (existing != null) {
                results += existing.copy(result = "duplicate")
                continue
            }

            val current = store.getTask(op.taskId)
            if (current == null) {
                val rejected = SyncOperationResultDto(
                    operationId = op.operationId,
                    result = "rejected",
                    reason = "Görev bulunamadı."
                )
                store.saveProcessedOperation(op.operationId, userId, request.deviceId, rejected)
                results += rejected
                continue
            }

            val outcome = when (op.type) {
                "CHANGE_STATUS" -> handleStatusChange(op, current)
                "CHANGE_PRIORITY" -> handlePriorityChange(op, current)
                "ADD_NOTE" -> handleAddNote(op, current)
                else -> reject(op, current, "Desteklenmeyen işlem türü: ${op.type}")
            }

            store.saveProcessedOperation(op.operationId, userId, request.deviceId, outcome)
            results += outcome

            appliedOrProcessedCount++
            if (FaultController.shouldFailMidBatch(appliedOrProcessedCount)) {
                throw MidBatchFaultException("simulated failMidBatch after $appliedOrProcessedCount ops")
            }
        }


        return SyncResponse(results = results)
    }

    private suspend fun handleStatusChange(
        op: SyncOperationDto,
        current: TaskDto
    ): SyncOperationResultDto {
        val targetRaw = (op.payload["status"] as? JsonPrimitive)?.content
        val targetStatus = runCatching { TaskStatus.valueOf(targetRaw ?: "") }.getOrNull()
            ?: return reject(op, current, "Geçersiz durum değeri.")

        val currentStatus = TaskStatus.valueOf(current.status)
        if (!currentStatus.canTransitionTo(targetStatus)) {
            return reject(op, current, "Durum yalnızca ASSIGNED -> STARTED -> COMPLETED sırasıyla ilerler.")
        }

        if (targetStatus == TaskStatus.COMPLETED && !store.hasAnyNote(current.id)) {
            return reject(op, current, "Notu olmayan görev tamamlanamaz.")
        }

        if (op.baseVersion != current.version && current.status != targetStatus.name) {
            return SyncOperationResultDto(
                operationId = op.operationId,
                result = "conflict",
                reason = "Durum başka bir cihazda değiştirildi.",
                task = current
            )
        }

        val updated = store.updateTask(
            current.copy(
                status = targetStatus.name,
                version = current.version + 1
            )
        )
        return SyncOperationResultDto(op.operationId, "applied", task = updated)
    }

    private suspend fun handlePriorityChange(
        op: SyncOperationDto,
        current: TaskDto
    ): SyncOperationResultDto {
        if (current.status == TaskStatus.COMPLETED.name) {
            return reject(op, current, "Tamamlanan görevin önceliği değiştirilemez.")
        }

        val targetRaw = (op.payload["priority"] as? JsonPrimitive)?.content
        val targetPriority = runCatching { TaskPriority.valueOf(targetRaw ?: "") }.getOrNull()
            ?: return reject(op, current, "Geçersiz öncelik değeri.")

        if (op.baseVersion != current.version && current.priority != targetPriority.name) {
            return SyncOperationResultDto(
                operationId = op.operationId,
                result = "conflict",
                reason = "Öncelik başka bir cihazda değiştirildi.",
                task = current
            )
        }

        val updated = store.updateTask(
            current.copy(
                priority = targetPriority.name,
                version = current.version + 1
            )
        )
        return SyncOperationResultDto(op.operationId, "applied", task = updated)
    }

    private suspend fun handleAddNote(
        op: SyncOperationDto,
        current: TaskDto
    ): SyncOperationResultDto {
        val text = ((op.payload["text"] as? JsonPrimitive)?.content).orEmpty().trim()
        if (text.isEmpty()) {
            return reject(op, current, "Not metni boş olamaz.")
        }

        store.addNote(current.id, text)
        val updated = store.updateTask(
            current.copy(
                notesCount = current.notesCount + 1,
                version = current.version + 1
            )
        )
        return SyncOperationResultDto(op.operationId, "applied", task = updated)
    }

    private fun reject(op: SyncOperationDto, current: TaskDto, reason: String) =
        SyncOperationResultDto(
            operationId = op.operationId,
            result = "rejected",
            reason = reason,
            task = current
        )
}

class MidBatchFaultException(message: String) : RuntimeException(message)
