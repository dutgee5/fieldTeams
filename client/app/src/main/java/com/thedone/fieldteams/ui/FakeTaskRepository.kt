package com.thedone.fieldteams.ui

import com.thedone.fieldteams.domain.model.ConflictInfo
import com.thedone.fieldteams.domain.model.SyncStatus
import com.thedone.fieldteams.domain.model.Task
import com.thedone.fieldteams.domain.model.TaskNote
import com.thedone.fieldteams.domain.model.TaskPriority
import com.thedone.fieldteams.domain.model.TaskStatus
import com.thedone.fieldteams.domain.repository.TaskDetailData
import com.thedone.fieldteams.domain.repository.TaskRepository
import com.thedone.fieldteams.domain.repository.TaskWithSync
import com.thedone.fieldteams.domain.sync.SyncScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.UUID


class NoOpSyncScheduler : SyncScheduler {
    override fun scheduleImmediateSync() = Unit
}

class FakeTaskRepository : TaskRepository {

    private val tasks = MutableStateFlow(
        listOf(
            Task(
                id = "1",
                title = "Su patlağı kontrolü",
                description = "Atatürk Cad. No: 14 önündeki hat kontrol edilecek.",
                status = TaskStatus.ASSIGNED,
                priority = TaskPriority.HIGH,
                teamId = "ekip-a",
                teamName = "Ekip A",
                version = 3,
                dueDate = "2026-12-31"
            ),
            Task(
                id = "2",
                title = "Aydınlatma direği onarımı",
                description = "Park içi 3 numaralı direk çalışmıyor.",
                status = TaskStatus.STARTED,
                priority = TaskPriority.NORMAL,
                teamId = "ekip-a",
                teamName = "Ekip A",
                version = 5
            ),
            Task(
                id = "3",
                title = "Kaldırım taşı yenileme",
                description = "Belediye önü geçiş bölgesi.",
                status = TaskStatus.COMPLETED,
                priority = TaskPriority.LOW,
                teamId = "ekip-a",
                teamName = "Ekip A",
                version = 8,
                notes = listOf(
                    TaskNote("n1", "3", "Onarım tamamlandı.", "u1", "2026-12-30T10:00:00Z")
                )
            )
        )
    )

    private val syncMap = MutableStateFlow(
        mapOf(
            "1" to SyncStatus.PENDING,
            "2" to SyncStatus.ERROR,
            "3" to SyncStatus.SENT
        )
    )

    private val rejectionMap = MutableStateFlow(
        mapOf("2" to "Örnek ret: Yetkiniz bu ekip için geçersiz.")
    )

    override fun observeTeamTasks(userId: String, teamId: String): Flow<List<TaskWithSync>> =
        tasks.map { list ->
            list.filter { it.teamId == teamId }.map { task ->
                TaskWithSync(task, syncMap.value[task.id] ?: SyncStatus.SENT)
            }
        }

    override fun observeTaskDetail(userId: String, taskId: String): Flow<TaskDetailData?> =
        tasks.map { list ->
            val task = list.firstOrNull { it.id == taskId } ?: return@map null
            TaskDetailData(
                task = task,
                syncStatus = syncMap.value[taskId] ?: SyncStatus.SENT,
                rejectionReason = rejectionMap.value[taskId]
            )
        }

    override fun observePendingCount(userId: String): Flow<Int> =
        syncMap.map { map -> map.values.count { it == SyncStatus.PENDING } }

    override suspend fun getTask(taskId: String): Task? =
        tasks.value.firstOrNull { it.id == taskId }

    override suspend fun getNoteCount(taskId: String): Int =
        getTask(taskId)?.notes?.size ?: 0

    override suspend fun enqueueStatusChange(userId: String, taskId: String, newStatus: TaskStatus) {
        tasks.update { list ->
            list.map { if (it.id == taskId) it.copy(status = newStatus, version = it.version + 1) else it }
        }
        syncMap.update { it + (taskId to SyncStatus.PENDING) }
    }

    override suspend fun enqueuePriorityChange(userId: String, taskId: String, newPriority: TaskPriority) {
        tasks.update { list ->
            list.map { if (it.id == taskId) it.copy(priority = newPriority, version = it.version + 1) else it }
        }
        syncMap.update { it + (taskId to SyncStatus.PENDING) }
    }

    override suspend fun enqueueAddNote(userId: String, taskId: String, text: String, authorId: String) {
        val note = TaskNote(UUID.randomUUID().toString(), taskId, text, authorId, "2026-12-30T17:20:00Z")
        tasks.update { list ->
            list.map { if (it.id == taskId) it.copy(notes = it.notes + note) else it }
        }
        syncMap.update { it + (taskId to SyncStatus.PENDING) }
    }

    override suspend fun acceptServerValue(conflict: ConflictInfo) = Unit
    override suspend fun keepLocalValue(userId: String, conflict: ConflictInfo) = Unit
    override suspend fun clearRejection(operationId: String) = Unit
}