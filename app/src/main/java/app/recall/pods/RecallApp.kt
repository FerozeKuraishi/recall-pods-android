package app.recall.pods

import android.app.Application
import android.content.ComponentCallbacks2
import app.recall.pods.ai.AiRuntime
import app.recall.pods.ai.logLabel
import app.recall.pods.diag.AppLogs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Releases loaded on-device AI engines under memory pressure so playback stays alive. */
class RecallApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        AppLogs.install(this) { logLabel(AiRuntime.activeSpec(it)) }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            appScope.launch { AiRuntime.unload() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        appScope.launch { AiRuntime.unload() }
    }
}
