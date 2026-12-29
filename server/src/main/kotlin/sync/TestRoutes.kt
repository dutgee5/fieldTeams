package com.example.sync


import com.example.db.FieldRecordsTable
import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.experimental.newSuspendedTransaction
import org.jetbrains.exposed.v1.jdbc.update
import java.util.*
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
    val delayMs: Long = 3000L,
    val afterOperations: Int? = null
)

@Serializable
data class FaultResponse(
    val mode: FaultMode,
    val delayMs: Long = 3000L,
    val afterOperations: Int? = null,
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
            val safeAfterOps = req.afterOperations?.coerceAtLeast(0)
            FaultController.set(req.mode, safeDelay, safeAfterOps)

            call.respond(
                HttpStatusCode.OK,
                FaultResponse(
                    mode = FaultController.mode(),
                    delayMs = FaultController.delayMillis(),
                    afterOperations = FaultController.afterOperations()
                )
            )
        }
    }
}