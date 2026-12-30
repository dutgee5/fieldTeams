package com.thedone.fieldteams.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey val key: String, // örn. "changes_cursor"
    val value: String,
)