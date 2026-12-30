package com.thedone.fieldteams.domain.usecase

import com.thedone.fieldteams.domain.model.TaskPriority
import com.thedone.fieldteams.domain.repository.TaskRepository
import com.thedone.fieldteams.domain.rules.RuleResult
import com.thedone.fieldteams.domain.rules.TaskRules
import com.thedone.fieldteams.domain.sync.SyncScheduler


class ChangeTaskPriorityUseCase(
    private val repository: TaskRepository,
    private val syncScheduler: SyncScheduler,
) {
    suspend operator fun invoke(
        userId: String,
        taskId: String,
        targetPriority: TaskPriority,
    ): RuleResult {
        val task = repository.getTask(taskId)
            ?: return RuleResult.Denied("Görev bulunamadı.")

        val check = TaskRules.validatePriorityChange(
            currentStatus = task.status,
            currentPriority = task.priority,
            targetPriority = targetPriority
        )
        if (check is RuleResult.Denied) return check

        repository.enqueuePriorityChange(userId, taskId, targetPriority)
        syncScheduler.scheduleImmediateSync()
        return RuleResult.Allowed
    }
}