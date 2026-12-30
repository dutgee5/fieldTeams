package com.thedone.fieldteams.data.remote

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SingleFlightTokenRefresher(
    private val tokenStore: TokenStore,
    private val refreshCall: suspend (refreshToken: String) -> AuthTokens?,
) {
    private val mutex = Mutex()


    private val _sessionExpired = MutableStateFlow(false)
    val sessionExpired: StateFlow<Boolean> = _sessionExpired.asStateFlow()

    fun markLoggedIn(tokens: AuthTokens) {
        tokenStore.saveTokens(tokens)
        _sessionExpired.value = false
    }

    // -
    suspend fun refreshIfNeeded(failedAccessToken: String): String? = mutex.withLock {
        val current = tokenStore.getTokens() ?: run {
            _sessionExpired.value = true
            return null
        }

        // Başka bir istek kilidi önce alıp token'ı yenilediyse tekrar refresh atma!
        if (current.accessToken != failedAccessToken) {
            return current.accessToken
        }

        val newTokens = refreshCall(current.refreshToken)
        if (newTokens == null) {
            // Oturum yenilenemedi; pending_operations'a DOKUNULMAZ (cihazda korunur)
            tokenStore.clearTokens()
            _sessionExpired.value = true
            return null
        }

        tokenStore.saveTokens(newTokens)
        _sessionExpired.value = false
        return newTokens.accessToken
    }
}