package app.recall.pods.diag

import android.app.Activity
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import app.recall.pods.BuildConfig
import app.recall.pods.ai.AiReports
import app.recall.pods.ai.AiRuntime
import app.recall.pods.policy.DownloadPolicy
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Local rolling diagnostic log and crash recorder. Nothing leaves the phone unless the user
 * chooses to email or copy the logs.
 */
object AppLogs {
    internal const val MAX_LOG_BYTES = 32_768
    internal const val MAX_EMAIL_CHARS = 20_000
    internal const val MAX_STACK_LINES = 25

    private const val PREFS_NAME = "app-logs"
    private const val KEY_LAST_CRASH_TS = "last_crash_ts"
    private const val KEY_DISMISSED_CRASH_TS = "dismissed_crash_ts"
    private const val KEY_LAST_EXIT_TS = "last_exit_ts"
    private const val LOGS_DIR = "logs"
    private const val EVENTS_FILE = "app-events.log"
    private const val CRASH_FILE = "last-crash.txt"

    private val installed = AtomicBoolean(false)
    private val fileLock = Any()
    @Volatile private var appContext: Context? = null

    private val hfTokenRegex = Regex("""\bhf_[A-Za-z0-9]{6,}\b""")
    private val skTokenRegex = Regex("""\bsk-[A-Za-z0-9_-]{8,}\b""")
    private val bearerRegex = Regex("""(?i)(Bearer\s+)\S+""")
    private val authHeaderRegex = Regex("""(?i)(Authorization:\s*)\S+""")
    private val urlUserInfoRegex = Regex("""(https?://)[^/\s@]+@""")

    internal fun scrub(text: String): String = text
        .replace(hfTokenRegex, "[redacted]")
        .replace(skTokenRegex, "[redacted]")
        .replace(bearerRegex, "$1[redacted]")
        .replace(authHeaderRegex, "$1[redacted]")
        .replace(urlUserInfoRegex, "$1[redacted]@")

    internal fun trimToTail(content: String, maxBytes: Int = MAX_LOG_BYTES): String {
        if (content.toByteArray(Charsets.UTF_8).size <= maxBytes) return content
        val lines = content.split('\n')
        val kept = ArrayDeque<String>()
        var bytes = 0
        for (i in lines.lastIndex downTo 0) {
            val line = lines[i]
            val lineBytes = line.toByteArray(Charsets.UTF_8).size + if (kept.isEmpty()) 0 else 1
            if (bytes + lineBytes > maxBytes) {
                if (kept.isEmpty()) {
                    // Single line exceeds maxBytes: keep its trailing slice that fits.
                    val raw = line.toByteArray(Charsets.UTF_8)
                    val start = (raw.size - maxBytes).coerceAtLeast(0)
                    return String(raw, start, raw.size - start, Charsets.UTF_8)
                }
                break
            }
            kept.addFirst(line)
            bytes += lineBytes
        }
        return kept.joinToString("\n")
    }

    internal fun formatEntry(
        timestamp: String,
        tag: String,
        message: String,
        stackTrace: String? = null,
    ): String = buildString {
        append(timestamp).append(" [").append(tag).append("] ").append(scrub(message).trim())
        if (!stackTrace.isNullOrBlank()) {
            val capped = scrub(stackTrace).lines().take(MAX_STACK_LINES).joinToString("\n")
            append('\n').append(capped)
        }
        append('\n')
    }

    internal fun buildEmailBody(
        deviceInfo: String,
        userNote: String,
        lastCrash: String?,
        recentEvents: String,
    ): String {
        val raw = buildString {
            val note = userNote.trim()
            if (note.isNotEmpty()) {
                appendLine("Note:")
                appendLine(note)
                appendLine()
            }
            appendLine("Device & app:")
            appendLine(deviceInfo.trim())
            if (!lastCrash.isNullOrBlank()) {
                appendLine()
                appendLine("Last crash:")
                appendLine(lastCrash.trim())
            }
            appendLine()
            appendLine("Recent errors:")
            if (recentEvents.isBlank()) append("(none recorded)")
            else append(recentEvents.trim())
        }
        val scrubbed = scrub(raw)
        return if (scrubbed.length <= MAX_EMAIL_CHARS) scrubbed
        else scrubbed.take(MAX_EMAIL_CHARS - 20) + "\n...(truncated)"
    }

    fun install(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (installed.compareAndSet(false, true)) {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching { writeJavaCrash(app, thread, throwable) }
                previous?.uncaughtException(thread, throwable)
            }
        }
        runCatching { captureHistoricalCrash(app) }
    }

    fun record(tag: String, message: String, error: Throwable? = null) {
        val ctx = appContext ?: return
        val safeMessage = scrub(message)
        val entry = formatEntry(nowUtc(), tag, safeMessage, error?.stackTraceToString())
        synchronized(fileLock) {
            runCatching {
                val file = eventsFile(ctx)
                file.parentFile?.mkdirs()
                val existing = if (file.isFile) file.readText(Charsets.UTF_8) else ""
                file.writeText(trimToTail(existing + entry, MAX_LOG_BYTES), Charsets.UTF_8)
            }
        }
        runCatching { Log.w("RecallPods/$tag", safeMessage, error) }
    }

    fun hasPendingCrash(context: Context): Boolean {
        val p = prefs(context)
        val lastCrash = p.getLong(KEY_LAST_CRASH_TS, 0L)
        val dismissed = p.getLong(KEY_DISMISSED_CRASH_TS, 0L)
        return lastCrash > dismissed && lastCrashFile(context).isFile
    }

    fun dismissPendingCrash(context: Context) {
        val p = prefs(context)
        val lastCrash = p.getLong(KEY_LAST_CRASH_TS, 0L)
        val dismissed = p.getLong(KEY_DISMISSED_CRASH_TS, 0L)
        if (lastCrash > dismissed) {
            p.edit().putLong(KEY_DISMISSED_CRASH_TS, lastCrash).apply()
        }
    }

    fun hasLogs(context: Context): Boolean =
        lastCrashFile(context).isFile || eventsFile(context).isFile

    fun clear(context: Context) {
        synchronized(fileLock) {
            runCatching { lastCrashFile(context).delete() }
            runCatching { eventsFile(context).delete() }
        }
        prefs(context).edit()
            .putLong(KEY_LAST_CRASH_TS, 0L)
            .putLong(KEY_DISMISSED_CRASH_TS, 0L)
            .apply()
    }

    fun buildReport(context: Context, userNote: String = ""): Pair<String, String> {
        val (lastCrash, recentEvents) = synchronized(fileLock) {
            val crash = runCatching { lastCrashFile(context).takeIf { it.isFile }?.readText(Charsets.UTF_8) }.getOrNull()
            val events = runCatching { eventsFile(context).takeIf { it.isFile }?.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
            crash to events
        }
        val subject = "Recall Pods ${if (!lastCrash.isNullOrBlank()) "crash " else ""}logs (v${BuildConfig.VERSION_NAME})"
        val body = buildEmailBody(deviceInfo(context), userNote, lastCrash, recentEvents)
        return subject to body
    }

    fun openEmail(context: Context, userNote: String = "") {
        val address = BuildConfig.AI_REPORT_EMAIL.trim()
        check(AiReports.isValidEmail(address)) { "Support email is not configured." }
        val (subject, body) = buildReport(context, userNote)
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null)).apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun writeJavaCrash(context: Context, thread: Thread, throwable: Throwable) {
        val now = System.currentTimeMillis()
        val trace = throwable.stackTraceToString()
        synchronized(fileLock) {
            val events = runCatching { eventsFile(context).takeIf { it.isFile }?.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
            val report = buildString {
                appendLine("Time: ${formatUtc(now)}")
                appendLine("Type: Uncaught exception")
                appendLine("Thread: ${thread.name}")
                appendLine("Device: ${deviceInfo(context)}")
                appendLine()
                appendLine(scrub(trace).lines().take(MAX_STACK_LINES * 2).joinToString("\n"))
                if (events.isNotBlank()) {
                    appendLine()
                    appendLine("Recent errors before crash:")
                    append(trimToTail(events, 4096))
                }
            }
            val file = lastCrashFile(context)
            file.parentFile?.mkdirs()
            file.writeText(report, Charsets.UTF_8)
        }
        prefs(context).edit().putLong(KEY_LAST_CRASH_TS, now).commit()
    }

    private fun captureHistoricalCrash(context: Context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        val top = am.getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull() ?: return
        val reason = top.reason
        if (reason != ApplicationExitInfo.REASON_CRASH_NATIVE &&
            reason != ApplicationExitInfo.REASON_ANR &&
            reason != ApplicationExitInfo.REASON_LOW_MEMORY
        ) return

        val p = prefs(context)
        val lastExitTs = p.getLong(KEY_LAST_EXIT_TS, 0L)
        if (top.timestamp <= lastExitTs) return
        p.edit().putLong(KEY_LAST_EXIT_TS, top.timestamp).apply()

        val lastCrashTs = p.getLong(KEY_LAST_CRASH_TS, 0L)
        if (top.timestamp <= lastCrashTs) return

        val reasonName = when (reason) {
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native crash"
            ApplicationExitInfo.REASON_ANR -> "App not responding (ANR)"
            ApplicationExitInfo.REASON_LOW_MEMORY -> "Low memory termination"
            else -> "Unexpected exit ($reason)"
        }
        val detail = top.description?.takeIf { it.isNotBlank() }?.let(::scrub) ?: "(no extra detail)"
        val traceSnippet = runCatching {
            top.traceInputStream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                reader.readLines().take(MAX_STACK_LINES).joinToString("\n")
            }
        }.getOrNull()

        val report = buildString {
            appendLine("Time: ${formatUtc(top.timestamp)}")
            appendLine("Type: $reasonName")
            appendLine("Detail: $detail")
            appendLine("Status: ${top.status}")
            appendLine("Device: ${deviceInfo(context)}")
            if (!traceSnippet.isNullOrBlank()) {
                appendLine()
                appendLine(scrub(traceSnippet))
            }
        }
        synchronized(fileLock) {
            val file = lastCrashFile(context)
            file.parentFile?.mkdirs()
            file.writeText(report, Charsets.UTF_8)
        }
        p.edit().putLong(KEY_LAST_CRASH_TS, top.timestamp).apply()
    }

    private fun deviceInfo(context: Context): String = runCatching {
        val model = AiRuntime.activeSpec(context)
        buildString {
            append("App: Recall Pods ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            append(" | Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            append(" | Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            append(" | Active model: ${model.displayName} (${model.runtime.name})")
            append(" | Wi-Fi only downloads: ${DownloadPolicy.wifiOnly(context)}")
        }
    }.getOrElse {
        "App: Recall Pods ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | " +
            "Device: ${Build.MANUFACTURER} ${Build.MODEL} | Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private fun eventsFile(context: Context) = File(File(context.filesDir, LOGS_DIR), EVENTS_FILE)
    private fun lastCrashFile(context: Context) = File(File(context.filesDir, LOGS_DIR), CRASH_FILE)
    private fun nowUtc() = formatUtc(System.currentTimeMillis())
    private fun formatUtc(ts: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(ts))
    }
}
