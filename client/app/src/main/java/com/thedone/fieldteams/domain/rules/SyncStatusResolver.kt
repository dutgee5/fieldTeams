package com.thedone.fieldteams.domain.rules

import com.thedone.fieldteams.domain.model.OperationState
import com.thedone.fieldteams.domain.model.SyncStatus


object SyncStatusResolver {

    fun resolve(states: List<OperationState>): SyncStatus = when{
        states.isEmpty() -> SyncStatus.SENT
        OperationState.CONFLICT in states -> SyncStatus.CONFLICT
        OperationState.REJECTED in states || OperationState.FAILED in states -> SyncStatus.ERROR
        else -> SyncStatus.PENDING
    }
}