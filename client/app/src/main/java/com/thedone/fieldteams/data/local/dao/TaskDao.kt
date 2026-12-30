package com.thedone.fieldteams.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.thedone.fieldteams.data.local.entity.TaskEntity
import com.thedone.fieldteams.data.local.entity.TaskNoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao{
    @Query("SELECT * FROM tasks WHERE teamId = :teamId ORDER BY id ASC")
    fun observeTasksByTeam(teamId: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    fun observeTaskById(taskId: String): Flow<TaskEntity?>

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTaskById(taskId: String): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun upsertTasks(tasks: List<TaskEntity>)

    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun upsertTask(task: TaskEntity)

    @Query("UPDATE tasks SET status = :status, version = :version WHERE id = :taskId")
    suspend fun updateStatus(taskId: String, status: String, version: Long)

    @Query("UPDATE tasks SET priority = :priority, version = :version WHERE id = :taskId")
    suspend fun updatePriority(taskId: String, priority: String, version: Long)

    @Query("SELECT * FROM task_notes WHERE taskId = :taskId ORDER BY createdAtIso ASC, id ASC")
    fun observeNotes(taskId: String): Flow<List<TaskNoteEntity>>

    @Query("SELECT COUNT(*) FROM task_notes WHERE taskId = :taskId")
    suspend fun countNotes(taskId: String): Int

    @Insert(onConflict = OnConflictStrategy.Companion.IGNORE) // Notlar yalnız eklenir, tekrar yazılmaz
    suspend fun insertNotes(notes: List<TaskNoteEntity>)

    @Insert(onConflict = OnConflictStrategy.Companion.IGNORE)
    suspend fun insertNote(note: TaskNoteEntity)
}