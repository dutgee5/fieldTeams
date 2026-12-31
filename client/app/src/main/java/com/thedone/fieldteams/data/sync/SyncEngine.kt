package com.thedone.fieldteams.data.sync

import android.util.Log
import com.thedone.fieldteams.data.remote.SyncOperationDto
import com.thedone.fieldteams.data.remote.SyncOperationResultDto
import com.thedone.fieldteams.data.remote.SyncRequest
import com.thedone.fieldteams.domain.model.OperationState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class SyncEngine(
    private val deviceId: String,
    private val local: SyncLocalStore,
    private val remote: SyncRemoteApi,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {

    suspend fun syncAll(userId: String): SyncRunOutcome {
        val pushOk = pushPending(userId)
        val pullOk = pullChanges(userId)
        return if (pushOk && pullOk) SyncRunOutcome.SUCCESS else SyncRunOutcome.RETRY
    }

    suspend fun pushPending(userId: String): Boolean {
        val pending = local.getReadyOperations(userId)
        if (pending.isEmpty()) return true

        val ids = pending.map { it.operationId }
        local.markOperationSyncing(ids)

        val request = SyncRequest(
            deviceId = deviceId,
            operations = pending.map { op ->
                SyncOperationDto(
                    operationId = op.operationId,
                    taskId = op.taskId,
                    type = op.type,
                    baseVersion = op.baseVersion,
                    payload = json.parseToJsonElement(op.payloadJson).jsonObject
                )
            }
        )

        val response = runCatching { remote.pushSync(request) }.getOrElse {
            // dropResponse / failMidBatch / ağ kopması -> tekrar denenecek (idempotent)
            local.markOperationFailed(ids)
            return false
        }

        val handledIds = mutableSetOf<String>()
        response.results.forEach { result ->
            handledIds += result.operationId
            applyOperationResult(result)
        }

        // Yanıtta dönmeyen işlem kaldıysa tekrar denemek üzere FAILED bırak
        val missingIds = ids.filterNot { it in handledIds }
        if (missingIds.isNotEmpty()) {
            local.markOperationFailed(missingIds)
            return false
        }
        return true
    }

    suspend fun pullChanges(userId: String): Boolean {
        val cursor = local.getCursor(userId)
        val changes = runCatching { remote.fetchChanges(cursor) }.getOrElse { error ->
            android.util.Log.e("SYNC", "GET /changes hata", error)
            return false
        }
        Log.d("SYNC", "Gelen gorev=${changes.tasks.size}, teamIds=${changes.tasks.map { it.teamId }.distinct()}")

        local.saveChanges(changes.tasks, changes.notes)
        changes.nextCursor?.let { local.saveCursor(userId, it) }
        return true
    }

    private suspend fun applyOperationResult(res: SyncOperationResultDto) {
        when (res.result) {
            "applied", "duplicate" -> {
                res.task?.let { snap ->
                    local.updateTaskSnapshot(snap.id, snap.version, snap.status, snap.priority)
                }
                local.deleteOperation(res.operationId)
            }

            "conflict" -> {
                local.markOperationResult(
                    operationId = res.operationId,
                    state = OperationState.CONFLICT,
                    reason = res.reason ?: "Aynı alan başka bir cihazda değiştirildi.",
                    serverVersion = res.task?.version,
                    serverStatus = res.task?.status,
                    serverPriority = res.task?.priority
                )
            }

            "rejected" -> {
                local.markOperationResult(
                    operationId = res.operationId,
                    state = OperationState.REJECTED,
                    reason = res.reason ?: "İşlem iş kuralına veya yetkiye aykırı.",
                    serverVersion = res.task?.version,
                    serverStatus = res.task?.status,
                    serverPriority = res.task?.priority
                )
            }

            else -> {
                local.markOperationFailed(listOf(res.operationId))
            }
        }
    }
}