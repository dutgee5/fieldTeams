package com.example.auth

import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.serialization.Serializable

@Serializable
data class RefreshRequest(
    val refreshToken: String
)

@Serializable
data class RefreshResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long
)

@Serializable
data class MeResponse(
    val userId: String,
    val role: String
)

@Serializable
private data class ErrorResponse(
    val error: String
)

@Serializable
data class CredentialsRequest(
    val username: String,
    val password: String
)

@Serializable
data class AuthResponse(
    val userId: String,
    val username: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long
)

fun Route.authRoutes(authService: AuthService) {
    route("/auth") {
        post("/refresh") {
            val body = runCatching { call.receive<RefreshRequest>() }.getOrNull()
            if (body == null || body.refreshToken.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, ErrorResponse("refreshToken is required"))
                return@post
            }

            when (val result = authService.refresh(body.refreshToken)) {
                is RefreshResult.Rotated -> call.respond(
                    HttpStatusCode.OK,
                    RefreshResponse(
                        accessToken = result.tokens.accessToken,
                        refreshToken = result.tokens.refreshToken,
                        expiresInSeconds = result.tokens.expiresInSeconds
                    )
                )
                RefreshResult.Invalid -> call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse("Invalid refresh token")
                )
                RefreshResult.Expired -> call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse("Refresh token expired")
                )
                RefreshResult.ReuseDetected -> call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse("Refresh token reuse detected")
                )
            }
        }

        post("/register") {
            val body = runCatching { call.receive<CredentialsRequest>() }.getOrNull()
            if (body == null || body.username.isBlank() || body.password.length < 6) {
                call.respond(HttpStatusCode.BadRequest, ErrorResponse("username and password (min 6 chars) are required"))
                return@post
            }

            when (val result = authService.register(body.username, body.password)) {
                RegisterResult.UsernameTaken -> call.respond(
                    HttpStatusCode.Conflict,
                    ErrorResponse("Username already exists")
                )
                is RegisterResult.Created -> call.respond(
                    HttpStatusCode.Created,
                    AuthResponse(
                        userId = result.userId.toString(),
                        username = result.username,
                        accessToken = result.tokens.accessToken,
                        refreshToken = result.tokens.refreshToken,
                        expiresInSeconds = result.tokens.expiresInSeconds
                    )
                )
            }
        }

        post("/login") {
            val body = runCatching { call.receive<CredentialsRequest>() }.getOrNull()
            if (body == null || body.username.isBlank() || body.password.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, ErrorResponse("username and password are required"))
                return@post
            }

            when (val result = authService.login(body.username, body.password)) {
                LoginResult.InvalidCredentials -> call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse("Invalid credentials")
                )
                is LoginResult.Authenticated -> call.respond(
                    HttpStatusCode.OK,
                    AuthResponse(
                        userId = result.userId.toString(),
                        username = result.username,
                        accessToken = result.tokens.accessToken,
                        refreshToken = result.tokens.refreshToken,
                        expiresInSeconds = result.tokens.expiresInSeconds
                    )
                )
            }
        }

    }

    authenticate("auth-jwt") {
        get("/me") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.payload?.subject
            val role = principal?.payload?.getClaim("role")?.asString()

            if (userId.isNullOrBlank() || role.isNullOrBlank()) {
                call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Invalid token claims"))
                return@get
            }

            call.respond(HttpStatusCode.OK, MeResponse(userId = userId, role = role))
        }
    }
}
