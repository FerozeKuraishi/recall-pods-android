package app.recall.pods.ui

/** One message for the snackbar. Every post gets a new [id], so the same text posted twice shows twice. */
data class UiMessage(val id: Long, val text: String, val isError: Boolean)

/** Hands out increasing ids. Thread-safe: the view model posts from IO coroutines too. */
internal class UiMessageIds {
    private var last = 0L
    @Synchronized
    fun next(text: String, isError: Boolean): UiMessage = UiMessage(++last, text, isError)
}

/** The message left after the snackbar for [id] has been handled: a newer message is kept. */
internal fun UiMessage?.afterConsuming(id: Long): UiMessage? = if (this?.id == id) null else this
