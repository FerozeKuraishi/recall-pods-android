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
import app.recall.pods.ai.ModelSpec
import app.recall.pods.diag.AppLogs
import app.recall.pods.diag.ErrorText
import app.recall.pods.feed.DownloadRejected
import app.recall.pods.feed.Net
import app.recall.pods.policy.DownloadGate
import app.recall.pods.policy.DownloadPolicy
import app.recall.pods.policy.NetworkDecision
import app.recall.pods.policy.WifiOnlyBlocked
import kotlinx.coroutines.CancellationException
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
        val modelId = inputData.getString(KEY_MODEL_ID) ?: return@withContext Result.failure(errorData(ERR_MISSING_ID))
        val spec = ModelCatalog.findById(applicationContext, modelId)
        val url = spec.downloadUrl ?: return@withContext Result.failure(errorData(ERR_NO_URL))
        val dest = ModelCatalog.fileFor(applicationContext, spec)
            ?: return@withContext Result.failure(errorData(ERR_NOT_FILE))

        val part = File(dest.path + ".part")
        val freeBytes = StatFs(applicationContext.filesDir.path).availableBytes
        if (!hasRoom(spec.sizeBytes, if (part.isFile) part.length() else 0L, freeBytes)) return@withContext Result.failure(errorData(ERR_NO_SPACE))

        // Check download policy before starting foreground work.
        if (DownloadPolicy.decision(applicationContext) != NetworkDecision.ALLOWED) {
            return@withContext Result.retry()
        }

        ensureChannel()
        // Android refuses this when it restarts an interrupted download while the app is in the background.
        // The download still resumes as ordinary background work instead of failing.
        try { setForeground(foregroundInfo(spec.displayName, 0, indeterminate = true)) }
        catch (e: IllegalStateException) { Log.w("ModelDownload", "Continuing without a foreground service", e) }

        val token = downloadToken(spec, AiRuntime.settings(applicationContext).hfToken)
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
                    onVerifying = { setProgressAsync(Data.Builder().putString(KEY_MODEL_ID, spec.id).putString(KEY_PHASE, PHASE_VERIFYING).putLong(KEY_DONE, spec.sizeBytes).putLong(KEY_TOTAL, spec.sizeBytes).putInt(KEY_PERCENT, 100).build()) },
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
                spec.sha256?.let { sha -> runCatching { ModelCatalog.markVerified(dest, sha) } }
                // Success: reset the failure counter.
                applicationContext.getSharedPreferences("model-download", Context.MODE_PRIVATE)
                    .edit().remove("failures:" + spec.id).apply()
                Result.success(Data.Builder().putString(KEY_MODEL_ID, spec.id).build())
            } catch (e: InterruptedException) {
                Result.failure(errorData(ERR_CANCELLED))
            } catch (e: CancellationException) { throw e }
            catch (e: WifiOnlyBlocked) {
                Result.retry()
            } catch (e: IOException) {
                if (isStopped) return@withLock Result.failure(errorData(ERR_CANCELLED))
                if (e is DownloadRejected) {
                    applicationContext.getSharedPreferences("model-download", Context.MODE_PRIVATE)
                        .edit().remove("failures:" + spec.id).apply()
                    AppLogs.record("ModelDownload", "model_download_failed", e, ErrorText.statusOf(e))
                    if (e.status == null) {
                        Result.failure(errorData(ERR_CHECKSUM))
                    } else {
                        Result.failure(errorData(ERR_REJECTED, e.status))
                    }
                } else {
                    val prefs = applicationContext.getSharedPreferences("model-download", Context.MODE_PRIVATE)
                    val previous = prefs.getInt("failures:" + spec.id, 0)
                    val failures = nextFailureCount(previous)
                    if (shouldGiveUp(failures, rejected = false)) {
                        prefs.edit().remove("failures:" + spec.id).apply()
                        AppLogs.record("ModelDownload", "model_download_failed", e, ErrorText.statusOf(e))
                        Result.failure(errorData(ERR_NETWORK, ErrorText.statusOf(e)))
                    } else {
                        prefs.edit().putInt("failures:" + spec.id, failures).apply()
                        Result.retry()
                    }
                }
            } catch (e: Exception) {
                applicationContext.getSharedPreferences("model-download", Context.MODE_PRIVATE)
                    .edit().remove("failures:" + spec.id).apply()
                AppLogs.record("ModelDownload", "model_download_failed", e, ErrorText.statusOf(e))
                Result.failure(errorData(ERR_FAILED))
            }
        }
    }

    private fun errorData(code: String, status: Int? = null) = Data.Builder().putString(KEY_ERROR, code).apply { if (status != null) putInt(KEY_STATUS, status) }.build()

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
        const val KEY_STATUS = "status"
        const val KEY_PHASE = "phase"
        const val PHASE_VERIFYING = "verifying"

        /** Public files download without a token. A saved token goes only to a model that needs one. */
        internal fun downloadToken(spec: ModelSpec, savedToken: String): String? =
            savedToken.trim().takeIf { spec.requiresToken && it.isNotEmpty() }

        /** Room for the rest of the file plus a 256 MB margin. */
        internal fun hasRoom(sizeBytes: Long, partBytes: Long, freeBytes: Long): Boolean {
            val remaining = (sizeBytes - partBytes).coerceAtLeast(0L)
            return remaining == 0L || freeBytes >= remaining + 256L * 1024 * 1024
        }
        private const val CHANNEL_ID = "model_downloads"
        private const val NOTIF_ID = 4201
        internal const val MAX_ATTEMPTS = 20
        private const val MODEL_TAG = "model:"

        const val ERR_MISSING_ID = "missing_id"
        const val ERR_NO_URL = "no_url"
        const val ERR_NOT_FILE = "not_file"
        const val ERR_NO_SPACE = "no_space"
        const val ERR_CANCELLED = "cancelled"
        const val ERR_REJECTED = "rejected"
        const val ERR_CHECKSUM = "checksum"
        const val ERR_NETWORK = "network"
        const val ERR_FAILED = "failed"

        private val writers = ConcurrentHashMap<String, Mutex>()
        internal fun writerLock(modelId: String): Mutex = writers.computeIfAbsent(modelId) { Mutex() }

        internal fun nextFailureCount(previous: Int): Int = previous + 1
        internal fun shouldGiveUp(failures: Int, rejected: Boolean): Boolean = rejected || failures >= MAX_ATTEMPTS

        /** What the screen says when a model download job failed. */
        internal fun failureText(code: String?, status: Int, modelName: String): String = when (code) {
            ERR_NO_SPACE -> "Not enough free storage for $modelName. Free some space, then download it again."
            ERR_REJECTED -> when (status) {
                401, 403 -> "The download server refused access to $modelName (HTTP $status)."
                404, 410 -> "$modelName is no longer at its download address (HTTP $status)."
                else -> "The download server refused $modelName (HTTP $status)."
            }
            ERR_CHECKSUM -> "The download of $modelName was damaged and was discarded. Download it again."
            ERR_NETWORK -> "The download of $modelName kept failing. Check your connection, then download it again."
            else -> "The download of $modelName did not finish. Try again."
        }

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
