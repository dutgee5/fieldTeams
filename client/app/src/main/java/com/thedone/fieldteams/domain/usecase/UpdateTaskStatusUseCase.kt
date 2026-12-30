package com.thedone.fieldteams.domain.usecase

import com.thedone.fieldteams.domain.model.TaskStatus
import com.thedone.fieldteams.domain.repository.TaskRepository
import com.thedone.fieldteams.domain.rules.RuleResult
import com.thedone.fieldteams.domain.rules.TaskRules
import com.thedone.fieldteams.domain.sync.SyncScheduler


class UpdateTaskStatusUseCase(
    private val repository: TaskRepository,
    private val syncScheduler: SyncScheduler,
) {
    suspend operator fun invoke(
        userId: String,
        taskId: String,
        targetStatus: TaskStatus,
    ): RuleResult {
        val task = repository.getTask(taskId)
            ?: return RuleResult.Denied("Görev bulunamadı.")
        val noteCount = repository.getNoteCount(taskId)

        val check = TaskRules.validateStatusChange(
            currentStatus = task.status,
            targetStatus = targetStatus,
            noteCount = noteCount
        )
        if (check is RuleResult.Denied) return check

        repository.enqueueStatusChange(userId, taskId, targetStatus)
        syncScheduler.scheduleImmediateSync()
        return RuleResult.Allowed
    }
}