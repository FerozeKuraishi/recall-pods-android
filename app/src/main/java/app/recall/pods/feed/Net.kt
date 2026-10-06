package app.recall.pods.feed

import app.recall.pods.model.Candidate
import app.recall.pods.model.ParsedFeed
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** All network access to public podcast feeds and the iTunes directory. No cloud AI is involved. */
object Net {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).followRedirects(true).build()

    private const val UA = "RecallPods/0.1 (personal podcast app)"

    fun getString(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code} for $url")
            return r.body.string()
        }
    }

    fun fetchFeed(url: String): ParsedFeed = FeedParser.parse(getString(url))

    /** Streams [url] into [dest] via a .part file so an interrupted download never looks complete. */
    fun download(url: String, dest: File, onProgress: (Long, Long) -> Unit = { _, _ -> }) {
        dest.parentFile?.mkdirs()
        val part = File(dest.path + ".part")
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code} for $url")
            val total = r.body.contentLength()
            r.body.byteStream().use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n); done += n
                        onProgress(done, total)
                    }
                }
            }
        }
        if (!part.renameTo(dest)) { part.copyTo(dest, overwrite = true); part.delete() }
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
        }
    }
}
