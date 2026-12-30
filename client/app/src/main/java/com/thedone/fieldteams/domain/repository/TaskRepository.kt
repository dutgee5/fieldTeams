package com.thedone.fieldteams.domain.repository

import com.thedone.fieldteams.domain.model.ConflictInfo
import com.thedone.fieldteams.domain.model.SyncStatus
import com.thedone.fieldteams.domain.model.Task
import com.thedone.fieldteams.domain.model.TaskPriority
import com.thedone.fieldteams.domain.model.TaskStatus
import kotlinx.coroutines.flow.Flow

data class TaskWithSync(
    val task: Task,
    val syncStatus: SyncStatus,
)

data class TaskDetailData(
    val task: Task,
    val syncStatus: SyncStatus,
    val rejectionReason: String? = null,
    val activeConflict: ConflictInfo? = null,
)

interface TaskRepository {

    fun observeTeamTasks(userId: String, teamId: String): Flow<List<TaskWithSync>>
    fun observeTaskDetail(userId: String, taskId: String): Flow<TaskDetailData?>
    fun observePendingCount(userId: String): Flow<Int>

    suspend fun getTask(taskId: String): Task?
    suspend fun getNoteCount(taskId: String): Int

    // önce locale yaz sonra kuyruğa ekle
    suspend fun enqueueStatusChange(userId: String, taskId: String, newStatus: TaskStatus)
    suspend fun enqueuePriorityChange(userId: String, taskId: String, newPriority: TaskPriority)
    suspend fun enqueueAddNote(userId: String, taskId: String, text: String, authorId: String)

    //çakışma
    suspend fun acceptServerValue(conflict: ConflictInfo)
    suspend fun keepLocalValue(userId: String, conflict: ConflictInfo)

    suspend fun clearRejection(operationId: String)

}