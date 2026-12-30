package com.thedone.fieldteams.ui.taskdetail

import com.thedone.fieldteams.domain.model.SyncStatus
import com.thedone.fieldteams.domain.model.TaskNote
import com.thedone.fieldteams.domain.model.TaskPriority
import com.thedone.fieldteams.domain.model.TaskStatus

data class TaskDetailUiState(
    val isLoading: Boolean = true,
    val title: String = "",
    val description: String = "",
    val status: TaskStatus = TaskStatus.ASSIGNED,
    val priority: TaskPriority = TaskPriority.NORMAL,
    val teamName: String = "",
    val dueDate: String? = null, // v2 opsiyonel alan
    val notes: List<TaskNote> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.SENT,
    val rejectionReason: String? = null,
    val conflict: ConflictUi? = null,
    val allowedNextStatuses: List<TaskStatus> = emptyList(),
    val canComplete: Boolean = false,
    val canChangePriority: Boolean = true,
    val noteInput: String = "",
    val feedbackMessage: String? = null,
)