package com.example.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class SyncRequest(
    val deviceId: String,
    val operations: List<SyncOperationDto>
)

@Serializable
data class SyncOperationDto(
    val operationId: String,
    val taskId: String,
    val type: String, // CHANGE_STATUS | CHANGE_PRIORITY | ADD_NOTE
    val baseVersion: Long,
    val payload: Map<String, JsonElement> = emptyMap()
)

@Serializable
data class SyncResponse(
    val results: List<SyncOperationResultDto>
)

@Serializable
data class SyncOperationResultDto(
    val operationId: String,
    val result: String, // applied | duplicate | conflict | rejected
    val reason: String? = null,
    val task: TaskDto? = null
)

@Serializable
data class TaskDto(
    val id: String,
    val version: Long,
    val title: String,
    val description: String,
    val status: String,   // ASSIGNED | STARTED | COMPLETED
    val priority: String, // LOW | NORMAL | HIGH
    val teamId: String,
    val notesCount: Int = 0,
    val dueDate: String? = null,
)

@Serializable
data class NoteDto(
    val id: String,
    val taskId: String,
    val text: String,
    val createdAtEpochMs: Long
)

@Serializable
data class ChangesResponse(
    val tasks: List<TaskDto>,
    val notes: List<NoteDto>,
    val nextCursor: String
)