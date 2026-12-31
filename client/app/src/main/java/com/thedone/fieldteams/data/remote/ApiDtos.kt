package com.thedone.fieldteams.data.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
)

@Serializable
data class RefreshRequest(
    val refreshToken: String,
)

@Serializable
data class TokenResponse(
    val accessToken: String,
    val refreshToken: String,
)

@Serializable
data class TaskDto(
    val id: String,
    val title: String,
    val description: String,
    val status: String,         // ASSIGNED | STARTED | COMPLETED
    val priority: String,       // LOW | NORMAL | HIGH
    val teamId: String,
    val teamName: String = teamId, // backendde yok
    val version: Long,
    val dueDate: String? = null, // v2 opsiyonel alan
)

@Serializable
data class NoteDto(
    val id: String,
    val taskId: String,
    val text: String,
    val authorId: String,
    val createdAtIso: String,
)

@Serializable
data class ChangesResponse(
    val tasks: List<TaskDto> = emptyList(),
    val notes: List<NoteDto> = emptyList(),
    val nextCursor: String? = null,
)

@Serializable
data class SyncOperationDto(
    val operationId: String,
    val taskId: String,
    val type: String,          // CHANGE_STATUS | CHANGE_PRIORITY | ADD_NOTE
    val baseVersion: Long,
    val payload: JsonObject,    // {"status":"STARTED"}  {"priority":"HIGH"} |
)

@Serializable
data class SyncRequest(
    val deviceId: String,
    val operations: List<SyncOperationDto>,
)

@Serializable
data class SyncTaskSnapshotDto(
    val id: String,
    val version: Long,
    val status: String,
    val priority: String,
)

@Serializable
data class SyncOperationResultDto(
    val operationId: String,
    val result: String,                    // applied  duplicate  conflict  rejected
    val reason: String? = null,
    val task: SyncTaskSnapshotDto? = null,
)

@Serializable
data class SyncResponse(
    val results: List<SyncOperationResultDto> = emptyList(),
)