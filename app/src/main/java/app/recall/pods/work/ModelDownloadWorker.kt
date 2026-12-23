package app.recall.pods.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.StatFs
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.recall.pods.R
import app.recall.pods.ai.AiRuntime
import app.recall.pods.ai.ModelCatalog
import app.recall.pods.diag.AppLogs
import app.recall.pods.feed.DownloadRejected
import app.recall.pods.feed.Net
import app.recall.pods.policy.DownloadPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Resumable foreground download worker for large on-device AI models so downloads survive
 * switching apps or locking the screen.
 */
class ModelDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val modelId = inputData.getString(KEY_MODEL_ID) ?: return@withContext Result.failure(errorData("Missing model id"))
        val spec = ModelCatalog.findById(applicationContext, modelId)
        val url = spec.downloadUrl ?: return@withContext Result.failure(errorData("${spec.displayName} has no download URL"))
        val dest = ModelCatalog.fileFor(applicationContext, spec)
            ?: return@withContext Result.failure(errorData("${spec.displayName} is not a file-backed model"))

        // Check free disk space (account for any bytes already downloaded in .part).
        val part = File(dest.path + ".part")
        val remainingNeeded = (spec.sizeBytes - if (part.isFile) part.length() else 0L).coerceAtLeast(0L)
        val freeBytes = StatFs(applicationContext.filesDir.path).availableBytes
        if (remainingNeeded > 0L && freeBytes < remainingNeeded + 256L * 1024 * 1024) {
            return@withContext Result.failure(errorData("Not enough free storage for ${spec.displayName}."))
        }

        ensureChannel()
        // Android refuses this when it restarts an interrupted download while the app is in the background.
        // The download still resumes as ordinary background work instead of failing.
        try { setForeground(foregroundInfo(spec.displayName, 0, indeterminate = true)) }
        catch (e: IllegalStateException) { Log.w("ModelDownload", "Continuing without a foreground service", e) }

        val token = AiRuntime.settings(applicationContext).hfToken.ifBlank { null }
        var lastEmitMs = 0L

        return@withContext try {
            Net.download(
                url = url,
                dest = dest,
                bearerToken = token,
                resume = true,
                expectedSha256 = spec.sha256,
                onProgress = { done, total ->
                    if (isStopped) throw InterruptedException("Download cancelled")
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 350L || (total > 0L && done >= total)) {
                        lastEmitMs = now
                        val pct = if (total > 0L) ((done * 100) / total).toInt().coerceIn(0, 100) else 0
                        setProgressAsync(
                            Data.Builder()
                                .putString(KEY_MODEL_ID, spec.id)
                                .putLong(KEY_DONE, done)
                                .putLong(KEY_TOTAL, if (total > 0L) total else spec.sizeBytes)
                                .putInt(KEY_PERCENT, pct)
                                .build(),
                        )
                        setForegroundAsync(foregroundInfo(spec.displayName, pct, indeterminate = total <= 0L))
                    }
                },
            )
            Result.success(Data.Builder().putString(KEY_MODEL_ID, spec.id).build())
        } catch (e: InterruptedException) {
            Result.failure(errorData("Download cancelled"))
        } catch (e: IOException) {
            // A dropped connection resumes from the partial file once the network is back.
            if (e is DownloadRejected || runAttemptCount >= MAX_ATTEMPTS) {
                AppLogs.record("ModelDownload", "Failed ${spec.id}: ${e.message}", e)
                Result.failure(errorData(e.message ?: e.javaClass.simpleName))
            } else {
                Result.retry()
            }
        } catch (e: Exception) {
            AppLogs.record("ModelDownload", "Failed ${spec.id}: ${e.message}", e)
            Result.failure(errorData(e.message ?: e.javaClass.simpleName))
        }
    }

    private fun errorData(msg: String) = Data.Builder().putString(KEY_ERROR, msg).build()

    private fun ensureChannel() {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Model downloads", NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    private fun foregroundInfo(title: String, percent: Int, indeterminate: Boolean): ForegroundInfo {
        val notif: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Downloading $title")
            .setContentText(if (indeterminate) "Starting download…" else "$percent% complete")
            .setProgress(100, percent, indeterminate)
            .setOngoing(true)
            .setSilent(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notif)
        }
    }

    companion object {
        const val WORK_NAME = "model-download"
        const val KEY_MODEL_ID = "model_id"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_PERCENT = "percent"
        const val KEY_ERROR = "error"
        private const val CHANNEL_ID = "model_downloads"
        private const val NOTIF_ID = 4201
        private const val MAX_ATTEMPTS = 20
        private const val MODEL_TAG = "model:"

        /** The model a download is for, known even before it reports any progress. */
        fun modelIdOf(info: WorkInfo): String? = info.tags.firstOrNull { it.startsWith(MODEL_TAG) }?.removePrefix(MODEL_TAG)

        fun enqueue(context: Context, modelId: String) {
            val network = DownloadPolicy.requiredNetworkType(DownloadPolicy.wifiOnly(context))
            val req = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setInputData(Data.Builder().putString(KEY_MODEL_ID, modelId).build())
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                .addTag(MODEL_TAG + modelId)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, req)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
