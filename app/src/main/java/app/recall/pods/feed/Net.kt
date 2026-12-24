package app.recall.pods.feed

import app.recall.pods.model.Candidate
import app.recall.pods.model.ParsedFeed
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** The server refused the file, or it is the wrong file. Trying again would not help. */
class DownloadRejected(message: String, val status: Int? = null) : IOException(message)

/** The server answered with an HTTP error status. The message never contains the address. */
class HttpError(val status: Int) : IOException("HTTP $status")

/** A text response bigger than the app will hold in memory, counted after decompression. */
class ResponseTooLarge(val limitBytes: Long) :
    IOException("Too large to load: more than ${limitBytes / (1024 * 1024)} MB.")

/** All network access to public podcast feeds, directory search, and opt-in model downloads. */
object Net {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).followRedirects(true).build()

    private const val UA = "RecallPods/0.1 (personal podcast app)"

    /** Feeds with a long archive are the largest text the app reads. */
    const val MAX_FEED_BYTES = 24L * 1024 * 1024
    /** Transcripts, web pages and directory answers. */
    const val MAX_TEXT_BYTES = 8L * 1024 * 1024

    fun getString(url: String, maxBytes: Long = MAX_TEXT_BYTES): String {
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw HttpError(r.code)
            return readBounded(r.body, maxBytes)
        }
    }

    /**
     * Reads at most [maxBytes] of the decoded body. OkHttp unzips gzip itself, so a small compressed
     * response that expands past the limit is refused too, before it is turned into a String.
     */
    internal fun readBounded(body: ResponseBody, maxBytes: Long): String {
        if (body.contentLength() > maxBytes) throw ResponseTooLarge(maxBytes)
        if (body.source().request(maxBytes + 1)) throw ResponseTooLarge(maxBytes)
        return body.string() // everything is buffered now; this applies the charset and any byte order mark
    }

    fun fetchFeed(url: String): ParsedFeed = FeedParser.parse(getString(url, MAX_FEED_BYTES))

    /** The token goes only to an https address. OkHttp also drops it when a redirect changes host or scheme. */
    internal fun bearerHeader(url: String, token: String?): String? =
        token?.trim()?.takeIf { it.isNotEmpty() && url.trim().startsWith("https://", ignoreCase = true) }?.let { "Bearer $it" }

    /**
     * Streams [url] into [dest] via a `.part` file. Supports HTTP Range resume when [resume] is
     * true, optional Bearer auth (e.g. Hugging Face token), and optional SHA-256 verification.
     * [onVerifying] runs once when every byte has arrived and the checksum check starts.
     */
    fun download(
        url: String,
        dest: File,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
        bearerToken: String? = null,
        resume: Boolean = false,
        expectedSha256: String? = null,
        onVerifying: () -> Unit = {},
    ) {
        dest.parentFile?.mkdirs()
        val part = File(dest.path + ".part")
        val existingBytes = if (resume && part.isFile) part.length() else 0L

        val reqBuilder = Request.Builder().url(url).header("User-Agent", UA)
        bearerHeader(url, bearerToken)?.let { reqBuilder.header("Authorization", it) }
        if (existingBytes > 0L) reqBuilder.header("Range", "bytes=$existingBytes-")

        client.newCall(reqBuilder.build()).execute().use { r ->
            // 416 means our partial file is already past EOF; start clean.
            if (r.code == 416 && existingBytes > 0L) {
                part.delete()
                return download(url, dest, onProgress, bearerToken, resume = false, expectedSha256 = expectedSha256, onVerifying = onVerifying)
            }
            if (r.code in 400..499 && r.code != 408 && r.code != 429) throw DownloadRejected("HTTP ${r.code}", r.code)
            if (!r.isSuccessful) throw HttpError(r.code)

            val appending = existingBytes > 0L && r.code == 206
            val contentLen = r.body.contentLength()
            val total = when {
                appending -> parseTotalFromContentRange(r.header("Content-Range"))
                    ?: if (contentLen > 0) existingBytes + contentLen else -1L
                else -> contentLen
            }
            var done = if (appending) existingBytes else 0L
            onProgress(done, total)

            r.body.byteStream().use { input ->
                FileOutputStream(part, appending).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        onProgress(done, total)
                    }
                }
            }
        }

        if (!expectedSha256.isNullOrBlank()) {
            onVerifying()
            val actual = sha256Hex(part)
            if (!actual.equals(expectedSha256.trim(), ignoreCase = true)) {
                part.delete()
                throw DownloadRejected("Checksum mismatch: the downloaded file is damaged.")
            }
        }
        if (!part.renameTo(dest)) {
            part.copyTo(dest, overwrite = true)
            part.delete()
        }
    }

    internal fun parseTotalFromContentRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val slash = header.lastIndexOf('/')
        if (slash < 0 || slash + 1 >= header.length) return null
        return header.substring(slash + 1).trim().toLongOrNull()
    }

    internal fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** iTunes Search API: free, no key. */
    fun searchDirectory(term: String, limit: Int = 8): List<Candidate> {
        val q = URLEncoder.encode(term, "UTF-8")
        val json = JSONObject(getString("https://itunes.apple.com/search?media=podcast&entity=podcast&limit=$limit&term=$q"))
        return parseResults(json)
    }

    fun lookupById(id: String): List<Candidate> =
        parseResults(JSONObject(getString("https://itunes.apple.com/lookup?id=$id&entity=podcast")))

    private fun parseResults(json: JSONObject): List<Candidate> {
        val arr = json.optJSONArray("results") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val feed = o.optString("feedUrl")
            if (feed.isBlank()) null else Candidate(
                title = o.optString("collectionName"), author = o.optString("artistName"), feedUrl = feed,
                artUrl = o.optString("artworkUrl600").ifBlank { null },
            )
        }.distinctBy { it.feedUrl } // the directory can list one feed under several entries (e.g. BBC shows)
    }
}
