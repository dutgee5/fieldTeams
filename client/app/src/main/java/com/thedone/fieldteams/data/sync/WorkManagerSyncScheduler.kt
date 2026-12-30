package com.thedone.fieldteams.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.thedone.fieldteams.domain.sync.SyncScheduler

class WorkManagerSyncScheduler(
    private val context: Context,
) : SyncScheduler {
    override fun scheduleImmediateSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context)
            .enqueueUniqueWork(UNIQUE_SYNC_WORK, ExistingWorkPolicy.KEEP, request)
    }

    companion object {
        const val UNIQUE_SYNC_WORK = "field_teams_sync"
    }
}