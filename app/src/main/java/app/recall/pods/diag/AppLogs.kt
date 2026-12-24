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
import app.recall.pods.policy.DownloadPolicy
import app.recall.pods.policy.SupportEmail
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Local rolling diagnostic log and crash recorder. Nothing leaves the phone unless the user
 * chooses to email or copy the logs.
 */
object AppLogs {
    internal const val MAX_LOG_BYTES = 32_768
    internal const val MAX_EMAIL_CHARS = 20_000
    internal const val MAX_NOTE_CHARS = 1000
    internal const val MAX_STACK_LINES = 25

    private const val PREFS_NAME = "app-logs"
    private const val KEY_LAST_CRASH_TS = "last_crash_ts"
    private const val KEY_DISMISSED_CRASH_TS = "dismissed_crash_ts"
    private const val KEY_LAST_EXIT_TS = "last_exit_ts"
    private const val KEY_LOG_FORMAT = "log_format"
    private const val LOGS_DIR = "logs"
    private const val EVENTS_FILE = "app-events.log"
    private const val CRASH_FILE = "last-crash.txt"

    private val installed = AtomicBoolean(false)
    private val fileLock = Any()
    @Volatile private var appContext: Context? = null
    @Volatile private var activeModelLabel: ((Context) -> String)? = null

    private val writer: ExecutorService =
        Executors.newSingleThreadExecutor { r -> Thread(r, "AppLogs").apply { isDaemon = true } }
    private val startup = CountDownLatch(1)

    suspend fun awaitStartup() { withContext(Dispatchers.IO) { startup.await(5, TimeUnit.SECONDS) } }

    private val hfTokenRegex = Regex("""\bhf_[A-Za-z0-9]{6,}\b""")
    private val skTokenRegex = Regex("""\bsk-[A-Za-z0-9_-]{8,}\b""")
    private val bearerRegex = Regex("""(?i)(Bearer\s+)\S+""")
    private val authHeaderRegex = Regex("""(?i)(Authorization:\s*)\S+""")
    private val urlUserInfoRegex = Regex("""(https?://)[^/\s@]+@""")
    private val urlQueryFragmentRegex = Regex("""(https?://[^\s?#]+)[?#]\S*""")
    private val eventCodeRegex = Regex("""^[a-z][a-z0-9_]{0,47}$""")
    private val componentRegex = Regex("""^[A-Za-z][A-Za-z0-9]{0,23}$""")

    internal fun scrub(text: String): String = text
        .replace(hfTokenRegex, "[redacted]")
        .replace(skTokenRegex, "[redacted]")
        .replace(bearerRegex, "$1[redacted]")
        .replace(authHeaderRegex, "$1[redacted]")
        .replace(urlUserInfoRegex, "$1[redacted]@")
        .replace(urlQueryFragmentRegex, "$1?[redacted]")

    internal fun safeCode(value: String, fallback: String): String =
        if (eventCodeRegex.matches(value)) value else fallback

    internal fun safeComponent(value: String): String =
        if (componentRegex.matches(value)) value else "App"

    internal fun safeFrames(error: Throwable?, max: Int = MAX_STACK_LINES): List<String> {
        if (error == null) return emptyList()
        val lines = mutableListOf<String>()
        val seen = mutableSetOf<Throwable>()
        var current: Throwable? = error
        var causeDepth = 0
        while (current != null && causeDepth < 5 && !seen.contains(current)) {
            seen.add(current)
            if (causeDepth > 0) {
                lines.add("caused by ${current.javaClass.name}")
                if (lines.size >= max) break
            }
            for (frame in current.stackTrace) {
                if (frame.className.startsWith("app.recall.pods")) {
                    lines.add("  at ${frame.className}.${frame.methodName}(${frame.fileName}:${frame.lineNumber})")
                    if (lines.size >= max) return lines
                }
            }
            current = current.cause
            causeDepth++
        }
        return lines
    }

    internal fun formatEvent(
        timestamp: String,
        component: String,
        event: String,
        error: Throwable?,
        status: Int?,
    ): String = buildString {
        val safeComp = safeComponent(component)
        val safeEvt = safeCode(event, "invalid_event")
        append(timestamp).append(" [").append(safeComp).append("] ").append(safeEvt)
        if (error != null) append(" error=").append(error.javaClass.name)
        if (status != null) append(" status=").append(status)
        append('\n')
        val frames = safeFrames(error)
        for (frame in frames) {
            append(frame).append('\n')
        }
    }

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
                    var start = (raw.size - maxBytes).coerceAtLeast(0)
                    // Advance past UTF-8 continuation bytes so we don't split a multi-byte character.
                    while (start < raw.size && (raw[start].toInt() and 0xC0) == 0x80) {
                        start++
                    }
                    return String(raw, start, raw.size - start, Charsets.UTF_8)
                }
                break
            }
            kept.addFirst(line)
            bytes += lineBytes
        }
        return kept.joinToString("\n")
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
        else {
            var cut = MAX_EMAIL_CHARS - 20
            // Do not split a surrogate pair.
            if (cut > 0 && scrubbed[cut - 1].isHighSurrogate()) cut--
            scrubbed.take(cut) + "\n...(truncated)"
        }
    }

    fun install(context: Context, activeModel: (Context) -> String) {
        activeModelLabel = activeModel
        val app = context.applicationContext
        appContext = app
        if (installed.compareAndSet(false, true)) {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try { writeJavaCrash(app, thread, throwable) } catch (_: Throwable) { }
                finally {
                    if (previous != null) previous.uncaughtException(thread, throwable)
                    else { android.os.Process.killProcess(android.os.Process.myPid()); kotlin.system.exitProcess(10) }
                }
            }
        }
        // Submit disk work to the background writer; nothing else in install touches disk.
        runCatching {
            writer.execute {
                try {
                    // Purge old-format logs that may contain private free text.
                    val p = prefs(app)
                    if (p.getInt(KEY_LOG_FORMAT, 1) < 2) {
                        synchronized(fileLock) {
                            runCatching { eventsFile(app).delete() }
                            runCatching { lastCrashFile(app).delete() }
                        }
                        p.edit().putInt(KEY_LOG_FORMAT, 2).apply()
                    }
                    runCatching { captureHistoricalCrash(app) }
                } finally {
                    startup.countDown()
                }
            }
        }
    }

    fun record(component: String, event: String, error: Throwable? = null, status: Int? = null) {
        val ctx = appContext ?: return
        val entry = formatEvent(nowUtc(), component, event, error, status)
        runCatching { writer.execute { appendEvent(ctx, entry) } }
        runCatching { Log.w("RecallPods/$component", entry) }
    }

    private fun appendEvent(context: Context, entry: String) {
        synchronized(fileLock) {
            runCatching {
                val file = eventsFile(context)
                file.parentFile?.mkdirs()
                val existing = if (file.isFile) file.readText(Charsets.UTF_8) else ""
                file.writeText(trimToTail(existing + entry, MAX_LOG_BYTES), Charsets.UTF_8)
            }
        }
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

    /** What a report is built from, read once, so a later event cannot change a draft the person reviewed. */
    data class LogSource(val device: String, val lastCrash: String?, val events: String) {
        val isEmpty: Boolean get() = lastCrash.isNullOrBlank() && events.isBlank()
    }

    /** Reads the saved logs once. Call it off the main thread. */
    fun readSource(context: Context): LogSource {
        val (lastCrash, recentEvents) = synchronized(fileLock) {
            val crash = runCatching { lastCrashFile(context).takeIf { it.isFile }?.readText(Charsets.UTF_8) }.getOrNull()
            val events = runCatching { eventsFile(context).takeIf { it.isFile }?.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
            crash to events
        }
        return LogSource(deviceInfo(context), lastCrash, recentEvents)
    }

    /** The exact subject and body for [source] and [userNote]. Pure: the same input always gives the same text. */
    internal fun composeReport(source: LogSource, userNote: String): Pair<String, String> {
        val subject = "Recall Pods ${if (!source.lastCrash.isNullOrBlank()) "crash " else ""}logs (v${BuildConfig.VERSION_NAME})"
        val body = buildEmailBody(source.device, userNote.take(MAX_NOTE_CHARS), source.lastCrash, source.events)
        return subject to body
    }

    /** The support address from the build, or null when none is configured. */
    fun supportAddress(): String? = BuildConfig.AI_REPORT_EMAIL.trim().takeIf { SupportEmail.isValid(it) }

    fun buildReport(context: Context, userNote: String = ""): Pair<String, String> =
        composeReport(readSource(context), userNote)

    fun openEmail(context: Context, subject: String, body: String) {
        val address = checkNotNull(supportAddress()) { "Support email is not configured." }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null)).apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun writeJavaCrash(context: Context, thread: Thread, throwable: Throwable) {
        val now = System.currentTimeMillis()
        val frames = safeFrames(throwable, MAX_STACK_LINES * 2)
        synchronized(fileLock) {
            val events = runCatching { eventsFile(context).takeIf { it.isFile }?.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
            val report = buildString {
                appendLine("Time: ${formatUtc(now)}")
                appendLine("Type: Uncaught exception")
                appendLine("Thread: ${thread.name}")
                appendLine("Device: ${basicDeviceInfo()}")
                appendLine()
                appendLine(throwable.javaClass.name)
                appendLine(frames.joinToString("\n"))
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

    internal enum class ExitKind { CRASH, LOW_MEMORY, IGNORE }

    internal fun classifyExit(reason: Int): ExitKind = when (reason) {
        ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR -> ExitKind.CRASH
        ApplicationExitInfo.REASON_LOW_MEMORY -> ExitKind.LOW_MEMORY
        else -> ExitKind.IGNORE
    }

    internal fun exitReport(reason: Int, status: Int, timestamp: String, device: String): String {
        val reasonName = when (reason) {
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native crash"
            ApplicationExitInfo.REASON_ANR -> "App not responding (ANR)"
            else -> "Unexpected exit ($reason)"
        }
        return buildString {
            appendLine("Time: $timestamp")
            appendLine("Type: $reasonName")
            appendLine("Status: $status")
            appendLine("Device: $device")
        }
    }

    private fun captureHistoricalCrash(context: Context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        val top = am.getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull() ?: return
        val reason = top.reason

        val p = prefs(context)
        val lastExitTs = p.getLong(KEY_LAST_EXIT_TS, 0L)
        if (top.timestamp <= lastExitTs) return
        p.edit().putLong(KEY_LAST_EXIT_TS, top.timestamp).apply()

        when (classifyExit(reason)) {
            ExitKind.IGNORE -> return
            ExitKind.LOW_MEMORY -> {
                val entry = formatEvent(formatUtc(top.timestamp), "App", "exit_low_memory", null, null)
                appendEvent(context, entry)
            }
            ExitKind.CRASH -> {
                val lastCrashTs = p.getLong(KEY_LAST_CRASH_TS, 0L)
                if (top.timestamp <= lastCrashTs) return
                val report = exitReport(reason, top.status, formatUtc(top.timestamp), basicDeviceInfo())
                synchronized(fileLock) {
                    val file = lastCrashFile(context)
                    file.parentFile?.mkdirs()
                    file.writeText(report, Charsets.UTF_8)
                }
                p.edit().putLong(KEY_LAST_CRASH_TS, top.timestamp).apply()
            }
        }
    }

    private fun basicDeviceInfo(): String =
        "App: Recall Pods ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | " +
            "Device: ${Build.MANUFACTURER} ${Build.MODEL} | Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    private fun deviceInfo(context: Context): String = runCatching {
        val label = activeModelLabel?.invoke(context) ?: error("not installed")
        buildString {
            append("App: Recall Pods ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            append(" | Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            append(" | Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            append(" | Active model: $label")
            append(" | Wi-Fi only downloads: ${DownloadPolicy.wifiOnly(context)}")
        }
    }.getOrElse { basicDeviceInfo() }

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
