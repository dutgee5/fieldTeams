package com.example.sync

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.request.receiveText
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

            val rawCursor = call.request.queryParameters["cursor"]
            if (!rawCursor.isNullOrBlank() && rawCursor.toLongOrNull() == null) {
                call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid cursor"))
                return@get
            }

            val response = runCatching {
                syncService.getChanges(rawCursor)
            }.getOrElse { ex ->
                call.application.environment.log.error("GET /changes failed for cursor=$rawCursor", ex)
                call.respond(
                    HttpStatusCode.InternalServerError,
                    ErrorResponse("Failed to load changes")
                )
                return@get
            }

            call.respond(HttpStatusCode.OK, response)
        }

        route("/sync") {
            post {

                val principal = call.principal<JWTPrincipal>()
                    ?: return@post call.respond(HttpStatusCode.Unauthorized)
                val userId = principal.payload.subject?.let {
                    runCatching { UUID.fromString(it) }.getOrNull()
                } ?: return@post call.respond(HttpStatusCode.Unauthorized)


                val req = try {
                    call.receive<SyncRequest>()
                } catch (e: Exception) {
                    call.application.environment.log.warn("POST /sync deserialize failed: ${e.localizedMessage}", e)
                    return@post call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("invalid request body: ${e.message ?: "parse error"}")
                    )
                }

                if (req.deviceId.isBlank()) {
                    return@post call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("deviceId is required")
                    )
                }


                when (FaultController.mode()) {
                    FaultMode.NONE -> Unit
                    FaultMode.DELAY -> kotlinx.coroutines.delay(FaultController.delayMillis().milliseconds)
                    FaultMode.DROP_RESPONSE, FaultMode.FAIL_MID_BATCH -> Unit
                }

                val res = try {
                    syncService.applyBatch(req, userId)
                } catch (_: MidBatchFaultException) {
                    return@post call.respond(
                        HttpStatusCode.InternalServerError,
                        ErrorResponse("simulated failMidBatch")
                    )
                }


                when (FaultController.mode()) {
                    FaultMode.DROP_RESPONSE -> {
                        return@post
                    }

                    FaultMode.FAIL_MID_BATCH -> {
                        return@post call.respond(
                            HttpStatusCode.InternalServerError,
                            ErrorResponse("simulated failMidBatch")
                        )
                    }

                    else -> call.respond(HttpStatusCode.OK, res)
                }
            }

        }
    }
}

