package com.example.sync

import com.example.db.FieldRecordsTable
import com.example.db.SyncOperationsTable
import com.example.db.TaskNotesTable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.experimental.newSuspendedTransaction
import org.jetbrains.exposed.v1.jdbc.update
import java.util.UUID
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.toKotlinUuid

@OptIn(ExperimentalUuidApi::class)
class ExposedSyncStore(
    private val json: Json = Json { ignoreUnknownKeys = true }
) : SyncStore {

    override suspend fun findProcessedOperation(operationId: String): SyncOperationResultDto? =
        newSuspendedTransaction {
            val row = SyncOperationsTable
                .selectAll()
                .where { SyncOperationsTable.operationId eq operationId }
                .firstOrNull() ?: return@newSuspendedTransaction null

            val status = row[SyncOperationsTable.status]
            val task = row[SyncOperationsTable.responseJson].let { raw ->
                runCatching { json.decodeFromString<TaskDto>(raw) }.getOrNull()
            }

            SyncOperationResultDto(
                operationId = operationId,
                result = status,
                reason = row[SyncOperationsTable.reason],
                task = task
            )
        }

    override suspend fun saveProcessedOperation(
        operationId: String,
        userId: UUID?,
        deviceId: String,
        result: SyncOperationResultDto
    ) {
        newSuspendedTransaction {
            val snapshot = result.task?.let { task -> json.encodeToString(task) } ?: "{}"
            val now = System.currentTimeMillis()

            SyncOperationsTable.insertIgnore {
                it[SyncOperationsTable.operationId] = operationId
                it[SyncOperationsTable.userId] = userId?.toKotlinUuid()
                it[SyncOperationsTable.deviceId] = deviceId
                it[status] = result.result
                it[reason] = result.reason
                it[responseJson] = snapshot
                it[createdAtEpochMs] = now
            }
        }
    }

    override suspend fun getTask(taskId: String): TaskDto? = newSuspendedTransaction {
        val uuid = parseKotlinUuid(taskId) ?: return@newSuspendedTransaction null
        val row = FieldRecordsTable
            .selectAll()
            .where { FieldRecordsTable.id eq uuid }
            .firstOrNull() ?: return@newSuspendedTransaction null

        val notesCount = TaskNotesTable
            .select(TaskNotesTable.id)
            .where { TaskNotesTable.taskId eq uuid }
            .count()
            .toInt()

        row.toTaskDto(notesCount)
    }

    override suspend fun hasAnyNote(taskId: String): Boolean = newSuspendedTransaction {
        val uuid = parseKotlinUuid(taskId) ?: return@newSuspendedTransaction false
        TaskNotesTable
            .select(TaskNotesTable.id)
            .where { TaskNotesTable.taskId eq uuid }
            .any()
    }

    override suspend fun updateTask(task: TaskDto): TaskDto = newSuspendedTransaction {
        val uuid = parseKotlinUuid(task.id) ?: return@newSuspendedTransaction task
        val now = System.currentTimeMillis()

        val updateCount = FieldRecordsTable.update({ FieldRecordsTable.id eq uuid }) {
            it[status] = task.status
            it[priority] = task.priority
            it[teamId] = task.teamId
            it[version] = task.version
            it[updatedAtEpochMs] = now
        }
        if (updateCount == 0) return@newSuspendedTransaction task

        val row = FieldRecordsTable
            .selectAll()
            .where { FieldRecordsTable.id eq uuid }
            .firstOrNull() ?: return@newSuspendedTransaction task

        val notesCount = TaskNotesTable
            .select(TaskNotesTable.id)
            .where { TaskNotesTable.taskId eq uuid }
            .count()
            .toInt()

        row.toTaskDto(notesCount)
    }

    override suspend fun addNote(taskId: String, text: String): NoteDto = newSuspendedTransaction {
        val taskUuid = parseKotlinUuid(taskId)
            ?: throw IllegalArgumentException("Invalid taskId UUID: $taskId")
        val noteUuid = UUID.randomUUID().toKotlinUuid()
        val now = System.currentTimeMillis()

        TaskNotesTable.insert {
            it[id] = noteUuid
            it[TaskNotesTable.taskId] = taskUuid
            it[body] = text
            it[createdAtEpochMs] = now
            it[changeSeq] = now
        }

        NoteDto(
            id = noteUuid.toString(),
            taskId = taskId,
            text = text,
            createdAtEpochMs = now
        )
    }

    override suspend fun getChanges(cursor: Long?): ChangesResponse = newSuspendedTransaction {
        val since = cursor ?: 0L

        val taskRows = FieldRecordsTable
            .selectAll()
            .where { FieldRecordsTable.updatedAtEpochMs greater since }
            .orderBy(FieldRecordsTable.updatedAtEpochMs, SortOrder.ASC)
            .toList()

        val noteRows = TaskNotesTable
            .selectAll()
            .where { TaskNotesTable.changeSeq greater since }
            .orderBy(TaskNotesTable.changeSeq, SortOrder.ASC)
            .toList()

        val taskIds = taskRows.map { it[FieldRecordsTable.id] }.distinct()


        val noteCounts: Map<kotlin.uuid.Uuid, Int> = if (taskIds.isEmpty()) {
            emptyMap()
        } else {
            TaskNotesTable
                .select(TaskNotesTable.taskId)
                .where { TaskNotesTable.taskId inList taskIds }
                .groupBy { it[TaskNotesTable.taskId] }
                .mapValues { it.value.size }
        }

        val tasks = taskRows.map { row ->
            row.toTaskDto(noteCounts[row[FieldRecordsTable.id]] ?: 0)
        }

        val notes = noteRows.map { row ->
            NoteDto(
                id = row[TaskNotesTable.id].toString(),
                taskId = row[TaskNotesTable.taskId].toString(),
                text = row[TaskNotesTable.body],
                createdAtEpochMs = row[TaskNotesTable.createdAtEpochMs]
            )
        }

        val maxTaskCursor = taskRows.maxOfOrNull { it[FieldRecordsTable.updatedAtEpochMs] } ?: since
        val maxNoteCursor = noteRows.maxOfOrNull { it[TaskNotesTable.changeSeq] } ?: since
        val nextCursor = maxOf(since, maxTaskCursor, maxNoteCursor).toString()

        ChangesResponse(
            tasks = tasks,
            notes = notes,
            nextCursor = nextCursor
        )
    }

    private fun parseKotlinUuid(raw: String) =
        runCatching { UUID.fromString(raw).toKotlinUuid() }.getOrNull()

    private fun ResultRow.toTaskDto(notesCount: Int) = TaskDto(
        id = this[FieldRecordsTable.id].toString(),
        version = this[FieldRecordsTable.version],
        title = this[FieldRecordsTable.title],
        description = this[FieldRecordsTable.description],
        status = this[FieldRecordsTable.status],
        priority = this[FieldRecordsTable.priority],
        teamId = this[FieldRecordsTable.teamId],
        notesCount = notesCount
    )
}