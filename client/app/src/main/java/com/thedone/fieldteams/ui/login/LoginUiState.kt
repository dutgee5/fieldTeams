package com.thedone.fieldteams.ui.login

data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val pendingLocalChangesCount: Int = 0,
    val errorMessage: String? = null,
)
