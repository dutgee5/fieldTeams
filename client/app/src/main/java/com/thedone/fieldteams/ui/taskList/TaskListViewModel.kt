package com.thedone.fieldteams.ui.taskList

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thedone.fieldteams.domain.repository.TaskRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class TaskListViewModel(
    private val userId: String,
    private val teamId: String,
    private val repo: TaskRepository,
    sessionExpired: StateFlow<Boolean> = MutableStateFlow(false),
) : ViewModel() {

    // 3 flow combinlendi
    val uiState: StateFlow<TaskListUiState> = combine(
        repo.observeTeamTasks(userId, teamId),
        repo.observePendingCount(userId),
        sessionExpired
    ) { items, pendingCount, isExpired ->
        TaskListUiState(
            tasks = items.map { (task, sync) ->
                TaskListItemUi(
                    id = task.id,
                    title = task.title,
                    status = task.status,
                    priority = task.priority,
                    teamName = task.teamName,
                    syncStatus = sync
                )
            },
            pendingCount = pendingCount,
            isExpired && pendingCount > 0
        )

    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TaskListUiState()
    )
}