package com.thedone.fieldteams.ui.taskdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thedone.fieldteams.domain.model.TaskPriority
import com.thedone.fieldteams.domain.model.TaskStatus
import com.thedone.fieldteams.domain.repository.TaskRepository
import com.thedone.fieldteams.domain.rules.RuleResult
import com.thedone.fieldteams.domain.rules.TaskRules
import com.thedone.fieldteams.domain.usecase.AddTaskNoteUseCase
import com.thedone.fieldteams.domain.usecase.ChangeTaskPriorityUseCase
import com.thedone.fieldteams.domain.usecase.ResolveConflictUseCase
import com.thedone.fieldteams.domain.usecase.UpdateTaskStatusUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TaskDetailViewModel(
    private val userId: String,
    private val taskId: String,
    private val repository: TaskRepository,
    private val updateStatus: UpdateTaskStatusUseCase,
    private val changePriority: ChangeTaskPriorityUseCase,
    private val addNote: AddTaskNoteUseCase,
    private val resolveConflict: ResolveConflictUseCase,
) : ViewModel() {

    private val noteInput = MutableStateFlow("")
    private val feedbackMessage = MutableStateFlow<String?>(null)

    val uiState = combine(
        repository.observeTaskDetail(userId, taskId),
        noteInput,
        feedbackMessage
    ) { detail, input, feedback ->
        if (detail == null) {
            return@combine TaskDetailUiState(isLoading = false, feedbackMessage = feedback)
        }
        val task = detail.task
        val conflictUi = detail.activeConflict?.let { info ->
            val check = TaskRules.canKeepLocalConflict(info, task.notes.size)
            ConflictUi(
                info = info,
                canKeepLocal = check is RuleResult.Allowed,
                keepLocalBlockedReason = (check as? RuleResult.Denied)?.reason
            )
        }

        TaskDetailUiState(
            isLoading = false,
            title = task.title,
            description = task.description,
            status = task.status,
            priority = task.priority,
            teamName = task.teamName,
            dueDate = task.dueDate,
            notes = task.notes,
            syncStatus = detail.syncStatus,
            rejectionReason = detail.rejectionReason,
            conflict = conflictUi,
            allowedNextStatuses = TaskRules.allowedNextStatus(task.status),
            canComplete = task.notes.isNotEmpty(),
            canChangePriority = task.status != TaskStatus.COMPLETED,
            noteInput = input,
            feedbackMessage = feedback
        )

    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TaskDetailUiState()
    )


    fun onNoteInputChanged(value: String) {
        noteInput.value = value
    }

    fun onStatusSelected(target: TaskStatus) = viewModelScope.launch {
        val result = updateStatus(userId, taskId, target)
        if (result is RuleResult.Denied) feedbackMessage.value = result.reason
    }

    fun onPrioritySelected(target: TaskPriority) = viewModelScope.launch {
        val result = changePriority(userId, taskId, target)
        if (result is RuleResult.Denied) feedbackMessage.value = result.reason
    }

    fun onAddNote() = viewModelScope.launch {
        val result = addNote(userId, taskId, noteInput.value, authorId = userId)
        when (result) {
            is RuleResult.Allowed -> noteInput.value = ""
            is RuleResult.Denied -> feedbackMessage.value = result.reason
        }
    }

    fun onResolveConflict(keepLocal: Boolean) = viewModelScope.launch {
        val active = uiState.value.conflict?.info ?: return@launch
        val result = resolveConflict(userId, active, keepLocal)
        if (result is RuleResult.Denied) feedbackMessage.value = result.reason
    }

    fun onFeedbackShown() {
        feedbackMessage.value = null
    }
}