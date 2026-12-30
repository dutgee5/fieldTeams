package com.thedone.fieldteams.domain.usecase

import com.thedone.fieldteams.domain.repository.TaskRepository
import com.thedone.fieldteams.domain.rules.RuleResult
import com.thedone.fieldteams.domain.sync.SyncScheduler

class AddTaskNoteUseCase(
    private val repository: TaskRepository,
    private val syncScheduler: SyncScheduler,
) {
    suspend operator fun invoke(
        userId: String,
        taskId: String,
        rawText: String,
        authorId: String,
    ): RuleResult {

        val text = rawText.trim()
        if (text.isEmpty()) {
            return RuleResult.Denied("Not metni boş olamaz.")
        }
        repository.getTask(taskId)
            ?: return RuleResult.Denied("Görev bulunamadı.")

        repository.enqueueAddNote(userId, taskId, text, authorId)
        syncScheduler.scheduleImmediateSync()
        return RuleResult.Allowed
    }
}