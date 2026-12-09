package io.github.nischaljs.hisab.backup

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import io.github.nischaljs.hisab.hisab
import java.util.concurrent.TimeUnit

class BackupWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val backup = applicationContext.hisab.backup
        if (backup.folder == null) return Result.success()
        return if (backup.runNow()) Result.success() else Result.retry()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("daily-backup", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
