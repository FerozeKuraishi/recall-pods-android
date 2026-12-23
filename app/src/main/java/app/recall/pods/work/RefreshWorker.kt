package app.recall.pods.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.recall.pods.data.Sync
import app.recall.pods.policy.DownloadPolicy
import java.util.concurrent.TimeUnit

/** Every few hours: look for new episodes, download the latest, delete what the rules say to. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val results = Sync.refreshAll(applicationContext)
        return if (results.isNotEmpty() && results.all { it.error != null }) Result.retry() else Result.success()
    }

    companion object {
        private const val NAME = "refresh"

        fun schedule(context: Context, replace: Boolean = false) {
            val network = DownloadPolicy.requiredNetworkType(DownloadPolicy.wifiOnly(context))
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(6, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(network)
                        .setRequiresStorageNotLow(true).build(),
                ).build()
            val policy = if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, policy, request)
        }
    }
}
