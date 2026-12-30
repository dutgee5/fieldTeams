package com.thedone.fieldteams.ui.taskdetail

import com.thedone.fieldteams.domain.model.ConflictInfo

data class ConflictUi(
    val info: ConflictInfo,
    val canKeepLocal: Boolean,
    val keepLocalBlockedReason: String?,
)