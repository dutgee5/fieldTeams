package com.example.sync


import com.example.db.FieldRecordsTable
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.experimental.newSuspendedTransaction
import org.jetbrains.exposed.v1.jdbc.update
import java.util.UUID
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.toKotlinUuid


@Serializable
data class ReassignRequest(
    val taskId: String,
    val teamId: String
)

@Serializable
data class FaultRequest(
    val mode: FaultMode,
    val delayMs: Long = 3000L
)

@Serializable
data class ErrorResponse(
    val error: String
)

@Serializable
data class ReassignResponse(
    val status: String,
    val taskId: String,
    val version: Long
)

@OptIn(ExperimentalUuidApi::class)
fun Route.testRoutes() {
    route("/test") {
        post("/reassign") {
            val req = runCatching { call.receive<ReassignRequest>() }.getOrNull()
            val uuid = runCatching { UUID.fromString(req?.taskId).toKotlinUuid() }.getOrNull()
            if (req == null || uuid == null || req.teamId.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, ErrorResponse("taskId and teamId are required"))
                return@post
            }

            val updatedVersion = newSuspendedTransaction {
                val current = FieldRecordsTable
                    .selectAll()
                    .where { FieldRecordsTable.id eq uuid }
                    .firstOrNull() ?: return@newSuspendedTransaction null

                val nextVersion = current[FieldRecordsTable.version] + 1L
                val now = System.currentTimeMillis()

                FieldRecordsTable.update({ FieldRecordsTable.id eq uuid }) { row ->
                    row[FieldRecordsTable.teamId] = req.teamId
                    row[FieldRecordsTable.version] = nextVersion
                    row[FieldRecordsTable.updatedAtEpochMs] = now
                }
                nextVersion
            }

            if (updatedVersion == null) {
                call.respond(HttpStatusCode.NotFound, ErrorResponse("task not found"))
            } else {
                call.respond(
                    HttpStatusCode.OK,
                    ReassignResponse(status = "reassigned", taskId = req.taskId, version = updatedVersion)
                )
            }
        }

        post("/fault") {
            val req = runCatching { call.receive<FaultRequest>() }.getOrNull()
            if (req == null) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse("Invalid fault payload. Allowed modes: ${FaultMode.entries.joinToString()}")
                )
                return@post
            }

            val safeDelay = req.delayMs.coerceIn(0L, 60_000L)
            FaultController.set(req.mode, safeDelay)
        }
    }
}