package com.thedone.fieldteams.ui.taskList

import com.thedone.fieldteams.domain.model.SyncStatus
import com.thedone.fieldteams.domain.model.TaskPriority
import com.thedone.fieldteams.domain.model.TaskStatus

data class TaskListItemUi(
    val id: String,
    val title: String,
    val status: TaskStatus,
    val priority: TaskPriority,
    val teamName: String,
    val syncStatus: SyncStatus,
)