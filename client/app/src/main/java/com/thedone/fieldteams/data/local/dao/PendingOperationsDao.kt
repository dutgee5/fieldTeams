package com.thedone.fieldteams.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.thedone.fieldteams.data.local.entity.PendingOperationEntity
import kotlinx.coroutines.flow.Flow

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

    @Insert(onConflict = OnConflictStrategy.Companion.IGNORE) // Aynı operationId iki kez eklenmez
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