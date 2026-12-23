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
import androidx.work.OneTimeWorkRequest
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
import app.recall.pods.policy.DownloadGate
import app.recall.pods.policy.DownloadPolicy
import app.recall.pods.policy.NetworkDecision
import app.recall.pods.policy.WifiOnlyBlocked
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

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

        // Check download policy before starting foreground work.
        if (DownloadPolicy.decision(applicationContext) != NetworkDecision.ALLOWED) {
            return@withContext Result.retry()
        }

        ensureChannel()
        // Android refuses this when it restarts an interrupted download while the app is in the background.
        // The download still resumes as ordinary background work instead of failing.
        try { setForeground(foregroundInfo(spec.displayName, 0, indeterminate = true)) }
        catch (e: IllegalStateException) { Log.w("ModelDownload", "Continuing without a foreground service", e) }

        val token = AiRuntime.settings(applicationContext).hfToken.ifBlank { null }
        var lastEmitMs = 0L
        val gate = DownloadGate.forContext(applicationContext)

        return@withContext writerLock(spec.id).withLock {
            try {
                Net.download(
                    url = url,
                    dest = dest,
                    bearerToken = token,
                    resume = true,
                    expectedSha256 = spec.sha256,
                    onProgress = { done, total ->
                        if (isStopped) throw InterruptedException("Download cancelled")
                        gate.check()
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
                // Success: reset the failure counter.
                applicationContext.getSharedPreferences("model-download", Context.MODE_PRIVATE)
                    .edit().remove("failures:" + spec.id).apply()
                Result.success(Data.Builder().putString(KEY_MODEL_ID, spec.id).build())
            } catch (e: InterruptedException) {
                Result.failure(errorData("Download cancelled"))
            } catch (e: WifiOnlyBlocked) {
                Result.retry()
            } catch (e: IOException) {
                if (e is DownloadRejected) {
                    applicationContext.getSharedPreferences("model-download", Context.MODE_PRIVATE)
                        .edit().remove("failures:" + spec.id).apply()
                    AppLogs.record("ModelDownload", "model_download_failed", e)
                    Result.failure(errorData(e.message ?: e.javaClass.simpleName))
                } else {
                    val prefs = applicationContext.getSharedPreferences("model-download", Context.MODE_PRIVATE)
                    val previous = prefs.getInt("failures:" + spec.id, 0)
                    val failures = nextFailureCount(previous)
                    if (shouldGiveUp(failures, rejected = false)) {
                        prefs.edit().remove("failures:" + spec.id).apply()
                        AppLogs.record("ModelDownload", "model_download_failed", e)
                        Result.failure(errorData(e.message ?: e.javaClass.simpleName))
                    } else {
                        prefs.edit().putInt("failures:" + spec.id, failures).apply()
                        Result.retry()
                    }
                }
            } catch (e: Exception) {
                applicationContext.getSharedPreferences("model-download", Context.MODE_PRIVATE)
                    .edit().remove("failures:" + spec.id).apply()
                AppLogs.record("ModelDownload", "model_download_failed", e)
                Result.failure(errorData(e.message ?: e.javaClass.simpleName))
            }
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
        internal const val MAX_ATTEMPTS = 20
        private const val MODEL_TAG = "model:"

        private val writers = ConcurrentHashMap<String, Mutex>()
        internal fun writerLock(modelId: String): Mutex = writers.computeIfAbsent(modelId) { Mutex() }

        internal fun nextFailureCount(previous: Int): Int = previous + 1
        internal fun shouldGiveUp(failures: Int, rejected: Boolean): Boolean = rejected || failures >= MAX_ATTEMPTS

        /** The model a download is for, known even before it reports any progress. */
        fun modelIdOf(info: WorkInfo): String? = info.tags.firstOrNull { it.startsWith(MODEL_TAG) }?.removePrefix(MODEL_TAG)

        /** The job the screen should follow: the unfinished one, else the one it already followed. */
        internal fun pickCurrentWork(infos: List<WorkInfo>, followingId: UUID?): WorkInfo? =
            infos.firstOrNull { !it.state.isFinished } ?: followingId?.let { id -> infos.firstOrNull { it.id == id } }

        /** A queued job that already ran at least once is sleeping in retry backoff. */
        internal fun shouldWake(state: WorkInfo.State, runAttemptCount: Int): Boolean =
            state == WorkInfo.State.ENQUEUED && runAttemptCount > 0

        internal fun buildRequest(modelId: String, wifiOnly: Boolean, id: UUID? = null): OneTimeWorkRequest {
            val builder = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setInputData(Data.Builder().putString(KEY_MODEL_ID, modelId).build())
                .setConstraints(Constraints.Builder().setRequiredNetworkType(DownloadPolicy.requiredNetworkType(wifiOnly)).build())
                .addTag(MODEL_TAG + modelId)
            if (id != null) builder.setId(id)
            return builder.build()
        }

        private fun unfinished(context: Context): List<WorkInfo> =
            runCatching { WorkManager.getInstance(context).getWorkInfosForUniqueWork(WORK_NAME).get() }.getOrDefault(emptyList()).filter { !it.state.isFinished }

        fun enqueue(context: Context, modelId: String) {
            val existing = unfinished(context).firstOrNull { modelIdOf(it) == modelId }
            if (existing != null) {
                WorkManager.getInstance(context).updateWork(buildRequest(modelId, DownloadPolicy.wifiOnly(context), existing.id))
                wake(context)
                return
            }
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, buildRequest(modelId, DownloadPolicy.wifiOnly(context)))
        }

        fun reconcile(context: Context): Int {
            val wifiOnly = DownloadPolicy.wifiOnly(context)
            var count = 0
            for (info in unfinished(context)) {
                val modelId = modelIdOf(info) ?: continue
                runCatching { WorkManager.getInstance(context).updateWork(buildRequest(modelId, wifiOnly, info.id)).get() }
                    .onSuccess { count++ }
            }
            return count
        }

        fun wake(context: Context): Boolean {
            if (DownloadPolicy.decision(context) != NetworkDecision.ALLOWED) return false
            val info = unfinished(context).firstOrNull { shouldWake(it.state, it.runAttemptCount) && modelIdOf(it) != null } ?: return false
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, buildRequest(modelIdOf(info)!!, DownloadPolicy.wifiOnly(context)))
            return true
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
