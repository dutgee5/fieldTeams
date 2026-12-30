package com.thedone.fieldteams.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "task_notes",
    indices = [Index("taskId")]
)
data class TaskNoteEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val text: String,
    val authorId: String,
    val createdAtIso: String,
)