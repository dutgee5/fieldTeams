package com.example.db

import org.jetbrains.exposed.v1.core.Table

object UsersTable : Table("users") {
    val id = uuid("id")
    val username = varchar("username", 64).uniqueIndex()
    val passwordHash = varchar("password_hash", 255)
    val role = varchar("role", 32)
    override val primaryKey = PrimaryKey(id)
}

object RefreshTokensTable : Table("refresh_tokens") {
    val id = uuid("id")
    val userId = uuid("user_id").references(UsersTable.id)
    val tokenHash = varchar("token_hash", 128).uniqueIndex()
    val expiresAtEpochSec = long("expires_at_epoch_sec")
    val revoked = bool("revoked")
    override val primaryKey = PrimaryKey(id)
}

object FieldRecordsTable : Table("field_records") {
    val id = uuid("id")
    val ownerId = uuid("owner_id").references(UsersTable.id)
    val payload = text("payload")
    val version = long("version")
    val updatedAtEpochMs = long("updated_at_epoch_ms")
    override val primaryKey = PrimaryKey(id)
}

object SyncOperationsTable : Table("sync_operations") {
    val operationId = varchar("operation_id", 128)
    val userId = uuid("user_id").references(UsersTable.id)
    val status = varchar("status", 32)
    val responseJson = text("response_json")
    val createdAtEpochMs = long("created_at_epoch_ms")
    override val primaryKey = PrimaryKey(operationId)
}
