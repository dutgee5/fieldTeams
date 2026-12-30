package com.thedone.fieldteams.data.remote


data class AuthTokens(
    val accessToken: String,
    val refreshToken: String,
)

interface TokenStore {
    fun getTokens(): AuthTokens?
    fun saveTokens(tokens: AuthTokens)
    fun clearTokens()
}


// bellekte tutar || -> EncryptedSharedPreferences
class InMemoryTokenStore : TokenStore {
    @Volatile
    private var tokens: AuthTokens? = null

    override fun getTokens(): AuthTokens? = tokens
    override fun saveTokens(tokens: AuthTokens) {
        this.tokens = tokens
    }

    override fun clearTokens() {
        tokens = null
    }
}

