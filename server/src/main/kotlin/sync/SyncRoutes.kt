package com.example.sync

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

fun Route.syncRoutes(syncService: SyncService) {
    authenticate("auth-jwt") {
        get("/changes") {
            val cursor = call.request.queryParameters["cursor"]
            val response = syncService.getChanges(cursor)
            call.respond(HttpStatusCode.OK, response)
        }

        route("/sync") {
            post {
                when (FaultController.mode()) {
                    FaultMode.NONE -> Unit
                    FaultMode.DELAY -> kotlinx.coroutines.delay(FaultController.delayMillis().milliseconds)
                    FaultMode.DROP_RESPONSE -> {
                        call.respond(HttpStatusCode.ServiceUnavailable, ErrorResponse("simulated dropResponse"))
                        return@post
                    }
                    FaultMode.FAIL_MID_BATCH -> {
                        call.respond(HttpStatusCode.InternalServerError, ErrorResponse("simulated failMidBatch"))
                        return@post
                    }
                }

                val req = runCatching { call.receive<SyncRequest>() }.getOrNull()
                if (req == null || req.deviceId.isBlank()) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("deviceId is required"))
                    return@post
                }

                val principal = call.principal<JWTPrincipal>()
                val userId = principal?.subject?.let { runCatching { UUID.fromString(it) }.getOrNull() }

                val res = syncService.applyBatch(req, userId)
                call.respond(HttpStatusCode.OK, res)
            }
        }
    }
}
