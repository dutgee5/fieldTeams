package com.thedone.fieldteams.data.sync

import com.thedone.fieldteams.data.remote.ChangesResponse
import com.thedone.fieldteams.data.remote.SyncRequest
import com.thedone.fieldteams.data.remote.SyncResponse

interface SyncRemoteApi {
    suspend fun pushSync(request: SyncRequest): SyncResponse
    suspend fun fetchChanges(cursor: String?): ChangesResponse
}