package com.example

import com.example.auth.AuthService
import com.example.auth.authRoutes
import com.example.sync.SyncService
import com.example.sync.syncRoutes
import com.example.sync.testRoutes
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.*
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable

@Serializable
private data class WhoAmIResponse(
    val userId: String,
    val role: String
)


fun Application.configureRouting(authService: AuthService, syncService: SyncService, enableTestEndpoints: Boolean) {
    routing {
        authRoutes(authService)

        authenticate("auth-jwt") {
            get("/me") {
                val principal = call.principal<JWTPrincipal>()
                    ?: return@get call.respond(HttpStatusCode.Unauthorized)

                val userId = principal.payload.subject
                    ?: return@get call.respond(HttpStatusCode.Unauthorized)

                val role = principal.payload.getClaim("role").asString().orEmpty()
                call.respond(HttpStatusCode.OK, WhoAmIResponse(userId = userId, role = role))
            }

            // syncRoutes
            syncRoutes(syncService)
        }
        if (enableTestEndpoints) {
            testRoutes()
        }
    }
}