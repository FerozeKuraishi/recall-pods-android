package app.recall.pods.ai

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.selects.select

/**
 * Waits until the system model is ready: [download] ending, or [isReady] turning true when checked
 * every [everyMs], whichever comes first. Android can finish the model in the background while ML Kit's
 * download never reports it, so the download's end is not the only sign. Returns whether it is ready;
 * a failed download still throws.
 */
internal suspend fun awaitSystemModel(
    download: suspend () -> Boolean,
    isReady: suspend () -> Boolean,
    everyMs: Long,
): Boolean = coroutineScope {
    val downloaded = async { download() || isReady() }
    val checked = async {
        while (true) {
            delay(everyMs)
            currentCoroutineContext().ensureActive()
            if (isReady()) break
        }
        true
    }
    val ready = select {
        downloaded.onAwait { it }
        checked.onAwait { it }
    }
    downloaded.cancel()
    checked.cancel()
    ready
}
