package app.recall.pods.diag

import app.recall.pods.feed.DownloadRejected
import app.recall.pods.feed.HttpError
import app.recall.pods.feed.ResponseTooLarge

/** Short, safe text for the screen and safe numbers for the log. Never repeats an exception message. */
object ErrorText {
    fun statusOf(e: Throwable?): Int? = when (e) {
        is DownloadRejected -> e.status
        is HttpError -> e.status
        else -> null
    }

    fun describe(e: Throwable?): String {
        if (e is DownloadRejected && e.status == null) return "The downloaded file was damaged. Try again."
        val s = statusOf(e)
        if (s != null) return when (s) {
            401, 403 -> "The server refused access (HTTP $s)."
            404, 410 -> "The file is no longer at its address (HTTP $s)."
            else -> "The server answered with an error (HTTP $s)."
        }
        if (e is ResponseTooLarge) return "This is too large to load (more than ${e.limitBytes / (1024 * 1024)} MB)."
        if (e is java.net.UnknownHostException || e is java.net.ConnectException ||
            e is java.net.SocketTimeoutException || e is java.net.NoRouteToHostException
        ) return "Could not reach the server. Check your connection."
        if (e is java.io.IOException) return "The connection failed. Check your connection and try again."
        return "Something went wrong (${e?.javaClass?.simpleName ?: "unknown error"})."
    }
}
