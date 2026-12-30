package com.thedone.fieldteams.domain.usecase

import com.thedone.fieldteams.domain.model.ConflictInfo
import com.thedone.fieldteams.domain.repository.TaskRepository
import com.thedone.fieldteams.domain.rules.RuleResult
import com.thedone.fieldteams.domain.rules.TaskRules
import com.thedone.fieldteams.domain.sync.SyncScheduler

class ResolveConflictUseCase(
    private val repository: TaskRepository,
    private val syncScheduler: SyncScheduler,
) {
    suspend operator fun invoke(
        userId: String,
        conflict: ConflictInfo,
        keepLocal: Boolean,
    ): RuleResult {
        if (!keepLocal) {
            repository.acceptServerValue(conflict)
            return RuleResult.Allowed
        }

        val noteCount = repository.getNoteCount(conflict.taskId)
        val check = TaskRules.canKeepLocalConflict(conflict, noteCount)
        if (check is RuleResult.Denied) return check

        repository.keepLocalValue(userId, conflict)
        syncScheduler.scheduleImmediateSync()
        return RuleResult.Allowed
    }
}