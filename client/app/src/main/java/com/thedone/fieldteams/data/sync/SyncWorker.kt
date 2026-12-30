package com.thedone.fieldteams.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

enum class SyncRunOutcome {
    SUCCESS,
    RETRY
}

fun interface SyncRunner {
    suspend fun runSync(): SyncRunOutcome
}

class SyncWorker(

    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val runner = SyncWorkerDependencies.syncRunner ?: return Result.success()

        return when (runner.runSync()) {
            SyncRunOutcome.SUCCESS -> Result.success()
            SyncRunOutcome.RETRY -> Result.retry()
        }
    }
}

//DI olmadığpından
object SyncWorkerDependencies {
    @Volatile
    var syncRunner: SyncRunner? = null
}