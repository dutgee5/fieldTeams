package com.thedone.fieldteams.domain.rules

import com.thedone.fieldteams.domain.model.ConflictInfo
import com.thedone.fieldteams.domain.model.OperationType
import com.thedone.fieldteams.domain.model.TaskPriority
import com.thedone.fieldteams.domain.model.TaskStatus

sealed interface RuleResult {
    data object Allowed : RuleResult
    data class Denied(val reason: String) : RuleResult
}

object TaskRules {

    // ATANDI -> Başladı -> Tamamlndı
    // Atlama yok geri dönülmez

    fun allowedNextStatus(current: TaskStatus): List<TaskStatus> = when (current) {

        TaskStatus.ASSIGNED -> listOf(TaskStatus.STARTED)
        TaskStatus.STARTED -> listOf(TaskStatus.COMPLETED)
        TaskStatus.COMPLETED -> emptyList()
    }

    //check status
    fun validateStatusChange(
        currentStatus: TaskStatus,
        targetStatus: TaskStatus,
        noteCount: Int,
    ): RuleResult {
        if (currentStatus == targetStatus) {
            return RuleResult.Denied("Görev zaten ${currentStatus.label} durumunda.")
        }
        if (targetStatus !in allowedNextStatus(currentStatus)) {
            return RuleResult.Denied(
                "Durum ${currentStatus.label} -> ${targetStatus.label} olarak değiştirilemez."
            )
        }
        if (targetStatus == TaskStatus.COMPLETED && noteCount <= 0) {
            return RuleResult.Denied("Notu olmayan görev tamamlanamaz.")
        }
        return RuleResult.Allowed
    }


    //Görev önceliği değişmez
    fun validatePriorityChange(
        currentStatus: TaskStatus,
        currentPriority: TaskPriority,
        targetPriority: TaskPriority,
    ): RuleResult {
        if (currentStatus == TaskStatus.COMPLETED) {
            return RuleResult.Denied("Tamamlanan görevin önceliği değiştirilemez.")
        }
        if (currentPriority == targetPriority) {
            return RuleResult.Denied("Öncelik zaten ${currentPriority.label}.")
        }
        return RuleResult.Allowed
    }


    // çakışmada userin değerini koru
    fun canKeepLocalConflict(
        conflict: ConflictInfo,
        currentNoteCount: Int,
    ): RuleResult = when (conflict.type) {
        OperationType.CHANGE_PRIORITY -> {
            val target = TaskPriority.fromWire(conflict.localValue)
                ?: return RuleResult.Denied("Geçersiz öncelik değeri.")
            validatePriorityChange(
                currentStatus = conflict.serverStatus,
                currentPriority = conflict.serverPriority,
                targetPriority = target
            )
        }

        OperationType.CHANGE_STATUS -> {
            val target = TaskStatus.fromWire(conflict.localValue)
                ?: return RuleResult.Denied("Geçersiz durum değeri.")
            validateStatusChange(
                currentStatus = conflict.serverStatus,
                targetStatus = target,
                noteCount = currentNoteCount
            )
        }

        OperationType.ADD_NOTE -> RuleResult.Allowed // Notlar yalnız eklenir
    }
}
