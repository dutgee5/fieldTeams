package com.thedone.fieldteams.ui.taskList

data class TaskListUiState(
    val tasks: List<TaskListItemUi> = emptyList(),
    val pendingCount: Int = 0,
    val sessionExpiredWithPendingData: Boolean = false,
)