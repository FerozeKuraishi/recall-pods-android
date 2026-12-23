package app.recall.pods

import app.recall.pods.diag.AppLogs
import app.recall.pods.diag.ErrorText
import app.recall.pods.feed.DownloadRejected
import app.recall.pods.feed.HttpError
import app.recall.pods.work.ModelDownloadWorker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ErrorEventsTest {

    private val secret = "https://feeds.example.com/private/SENTINELTOKEN123?key=SENTINELKEY456"

    @Test
    fun `describe HttpError 404`() {
        val text = ErrorText.describe(HttpError(404))
        assertEquals("The file is no longer at its address (HTTP 404).", text)
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `describe HttpError 401`() {
        val text = ErrorText.describe(HttpError(401))
        assertEquals("The server refused access (HTTP 401).", text)
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `describe HttpError 500`() {
        val text = ErrorText.describe(HttpError(500))
        assertEquals("The server answered with an error (HTTP 500).", text)
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `describe DownloadRejected with status 403`() {
        val text = ErrorText.describe(DownloadRejected("HTTP 403", 403))
        assertEquals("The server refused access (HTTP 403).", text)
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `describe DownloadRejected with null status`() {
        val text = ErrorText.describe(DownloadRejected("Checksum mismatch: the downloaded file is damaged."))
        assertEquals("The downloaded file was damaged. Try again.", text)
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `describe UnknownHostException`() {
        val text = ErrorText.describe(UnknownHostException(secret))
        assertEquals("Could not reach the server. Check your connection.", text)
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `describe SocketTimeoutException`() {
        val text = ErrorText.describe(SocketTimeoutException(secret))
        assertEquals("Could not reach the server. Check your connection.", text)
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `describe generic IOException`() {
        val text = ErrorText.describe(IOException(secret))
        assertEquals("The connection failed. Check your connection and try again.", text)
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `describe IllegalStateException`() {
        val text = ErrorText.describe(IllegalStateException(secret))
        assertEquals("Something went wrong (IllegalStateException).", text)
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `describe null`() {
        val text = ErrorText.describe(null)
        assertEquals("Something went wrong (unknown error).", text)
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `statusOf HttpError 404`() {
        assertEquals(404, ErrorText.statusOf(HttpError(404)))
    }

    @Test
    fun `statusOf DownloadRejected with status`() {
        assertEquals(403, ErrorText.statusOf(DownloadRejected("x", 403)))
    }

    @Test
    fun `statusOf plain IOException`() {
        assertNull(ErrorText.statusOf(IOException()))
    }

    @Test
    fun `statusOf null`() {
        assertNull(ErrorText.statusOf(null))
    }

    @Test
    fun `HttpError message is safe`() {
        assertEquals("HTTP 404", HttpError(404).message)
    }

    @Test
    fun `failureText no_space`() {
        val text = ModelDownloadWorker.failureText(ModelDownloadWorker.ERR_NO_SPACE, 0, "MyModel")
        assertTrue(text.contains("MyModel"))
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `failureText rejected 401`() {
        val text = ModelDownloadWorker.failureText(ModelDownloadWorker.ERR_REJECTED, 401, "MyModel")
        assertTrue(text.contains("MyModel"))
        assertTrue(text.contains("HTTP 401"))
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `failureText rejected 404`() {
        val text = ModelDownloadWorker.failureText(ModelDownloadWorker.ERR_REJECTED, 404, "MyModel")
        assertTrue(text.contains("MyModel"))
        assertTrue(text.contains("HTTP 404"))
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `failureText rejected 500`() {
        val text = ModelDownloadWorker.failureText(ModelDownloadWorker.ERR_REJECTED, 500, "MyModel")
        assertTrue(text.contains("MyModel"))
        assertTrue(text.contains("HTTP 500"))
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `failureText checksum`() {
        val text = ModelDownloadWorker.failureText(ModelDownloadWorker.ERR_CHECKSUM, 0, "MyModel")
        assertTrue(text.contains("MyModel"))
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `failureText network`() {
        val text = ModelDownloadWorker.failureText(ModelDownloadWorker.ERR_NETWORK, 0, "MyModel")
        assertTrue(text.contains("MyModel"))
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `failureText failed`() {
        val text = ModelDownloadWorker.failureText(ModelDownloadWorker.ERR_FAILED, 0, "MyModel")
        assertTrue(text.contains("MyModel"))
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `failureText null code`() {
        val text = ModelDownloadWorker.failureText(null, 0, "MyModel")
        assertTrue(text.contains("MyModel"))
        assertFalse(text.contains("SENTINEL"))
    }

    @Test
    fun `formatEvent contains status and error class but not sentinel`() {
        val formatted = AppLogs.formatEvent("2026-01-01 00:00:00Z", "Sync", "episode_download_failed", HttpError(404), 404)
        assertTrue(formatted.contains("status=404"))
        assertTrue(formatted.contains("error=app.recall.pods.feed.HttpError"))
        assertFalse(formatted.contains("SENTINEL"))
    }
}
