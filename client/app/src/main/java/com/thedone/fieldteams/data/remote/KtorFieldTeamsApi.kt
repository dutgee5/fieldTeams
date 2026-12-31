package com.thedone.fieldteams.data.remote

import com.thedone.fieldteams.data.sync.SyncRemoteApi
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.client.request.parameter

class UnauthorizedException : Exception("Oturum süresi doldu.")


class KtorFieldTeamsApi(
    private val baseUrl: String, // Emülatörde: "http://10.0.2.2:8080"
    private val client: HttpClient,
    private val tokenStore: TokenStore,
    private val tokenRefresher: SingleFlightTokenRefresher,
) : SyncRemoteApi {


    suspend fun login(username: String, password: String): AuthTokens {
        val response = client.post("$baseUrl/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(LoginRequest(username, password))
        }
        if (response.status != HttpStatusCode.OK) {
            throw Exception("Giriş başarısız (${response.status.value})")
        }
        val body: TokenResponse = response.body()
        val tokens = AuthTokens(body.accessToken, body.refreshToken)
        tokenRefresher.markLoggedIn(tokens)
        return tokens
    }

    suspend fun refresh(refreshToken: String): AuthTokens? = runCatching {
        val response = client.post("$baseUrl/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(RefreshRequest(refreshToken))
        }
        if (response.status != HttpStatusCode.OK) return@runCatching null
        val body: TokenResponse = response.body()
        AuthTokens(body.accessToken, body.refreshToken)
    }.getOrNull()

    override suspend fun pushSync(request: SyncRequest): SyncResponse {
        val response = executeWithAuthRefresh { token ->
            client.post("$baseUrl/sync") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }
        if (response.status != HttpStatusCode.OK) {
            throw Exception("POST /sync başarısız (${response.status.value})")
        }
        return response.body()
    }

    override suspend fun fetchChanges(cursor: String?): ChangesResponse {
        val response = executeWithAuthRefresh { token ->
            client.get("$baseUrl/changes") {
                header(HttpHeaders.Authorization, "Bearer $token")
                if (!cursor.isNullOrBlank()) {
                    parameter("cursor", cursor)
                }
            }
        }
        if (response.status != HttpStatusCode.OK) {
            throw Exception("GET /changes başarısız (${response.status.value})")
        }
        return response.body()
    }

    private suspend fun executeWithAuthRefresh(
        block: suspend (accessToken: String) -> HttpResponse,
    ): HttpResponse {
        val currentToken = tokenStore.getTokens()?.accessToken
            ?: throw UnauthorizedException()

        val firstResponse = block(currentToken)
        if (firstResponse.status != HttpStatusCode.Unauthorized) {
            return firstResponse
        }

        // 401 -> Tek kilitli refresh (5 eşzamanlı istek = 1 refresh çağrısı)
        val newToken = tokenRefresher.refreshIfNeeded(currentToken)
            ?: throw UnauthorizedException()

        return block(newToken)
    }
}