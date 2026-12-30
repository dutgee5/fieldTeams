package com.thedone.fieldteams.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao{
    @Query("SELECT * FROM tasks WHERE teamId = :teamId ORDER BY id ASC")
    fun observeTasksByTeam(teamId: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    fun observeTaskById(taskId: String): Flow<TaskEntity?>

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTaskById(taskId: String): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTasks(tasks: List<TaskEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: TaskEntity)

    @Query("UPDATE tasks SET status = :status, version = :version WHERE id = :taskId")
    suspend fun updateStatus(taskId: String, status: String, version: Long)

    @Query("UPDATE tasks SET priority = :priority, version = :version WHERE id = :taskId")
    suspend fun updatePriority(taskId: String, priority: String, version: Long)

    @Query("SELECT * FROM task_notes WHERE taskId = :taskId ORDER BY createdAtIso ASC, id ASC")
    fun observeNotes(taskId: String): Flow<List<TaskNoteEntity>>

    @Query("SELECT COUNT(*) FROM task_notes WHERE taskId = :taskId")
    suspend fun countNotes(taskId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE) // Notlar yalnız eklenir, tekrar yazılmaz
    suspend fun insertNotes(notes: List<TaskNoteEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNote(note: TaskNoteEntity)
}

@Dao
interface PendingOperationsDao {
    @Query("SELECT * FROM pending_operations WHERE ownerUserId = :userId ORDER BY createdAtSeq ASC")
    fun observeAllByOwner(userId: String): Flow<List<PendingOperationEntity>>

    @Query("SELECT * FROM pending_operations WHERE taskId = :taskId AND ownerUserId = :userId ORDER BY createdAtSeq ASC")
    fun observeByTask(taskId: String, userId: String): Flow<List<PendingOperationEntity>>

    @Query("""
        SELECT * FROM pending_operations
        WHERE ownerUserId = :userId AND state IN ('PENDING', 'FAILED')
        ORDER BY createdAtSeq ASC
    """)
    suspend fun getReadyToSync(userId: String): List<PendingOperationEntity>

    @Query("SELECT COUNT(*) FROM pending_operations WHERE ownerUserId = :userId AND state != 'REJECTED'")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("SELECT COALESCE(MAX(createdAtSeq), 0) FROM pending_operations")
    suspend fun getMaxSeq(): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE) // Aynı operationId iki kez eklenmez
    suspend fun insert(op: PendingOperationEntity)

    @Query("UPDATE pending_operations SET state = :state WHERE operationId IN (:ids)")
    suspend fun updateStates(ids: List<String>, state: String)

    @Query("""
        UPDATE pending_operations
        SET state = :state,
            reason = :reason,
            serverVersion = :serverVersion,
            serverStatus = :serverStatus,
            serverPriority = :serverPriority
        WHERE operationId = :operationId
    """)
    suspend fun markResult(
        operationId: String,
        state: String,
        reason: String?,
        serverVersion: Long?,
        serverStatus: String?,
        serverPriority: String?
    )

    @Query("DELETE FROM pending_operations WHERE operationId = :operationId")
    suspend fun deleteById(operationId: String)
}

@Dao
interface SyncMetadataDao {
    @Query("SELECT value FROM sync_metadata WHERE `key` = :key LIMIT 1")
    suspend fun get(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: SyncMetadataEntity)
}