package com.thedone.fieldteams.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val status: String,       // ASSIGNED, STARTED, COMPLETED
    val priority: String,     // LOW, NORMAL, HIGH
    val teamId: String,
    val teamName: String,
    val version: Long,
    val dueDate: String? = null, // v2 migration ile eklenir (v1'de yok)
)