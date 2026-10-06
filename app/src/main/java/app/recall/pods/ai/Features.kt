package app.recall.pods.ai

import android.content.Context
import app.recall.pods.data.Store
import app.recall.pods.feed.Net
import app.recall.pods.model.Candidate
import app.recall.pods.model.Episode

/** Find a podcast: a name, a pasted link, or a vague description. */
object Discover {
    private val appleId = Regex("/id(\\d{5,})")

    suspend fun find(context: Context, input: String): List<Candidate> {
        val text = input.trim()
        if (text.isEmpty()) return emptyList()

        if (text.startsWith("http", ignoreCase = true)) {
            // 1) It might be a feed itself.
            runCatching { Net.fetchFeed(text) }.onSuccess { feed ->
                return listOf(Candidate(feed.title, feed.author, text, feed.artUrl))
            }
            // 2) An Apple Podcasts link carries the directory id.
            appleId.find(text)?.let { m ->
                val hits = runCatching { Net.lookupById(m.groupValues[1]) }.getOrDefault(emptyList())
                if (hits.isNotEmpty()) return hits
            }
            // 3) Any other page (Spotify, a show's website): use its title as the search term.
            val title = runCatching { pageTitle(Net.getString(text)) }.getOrNull()
            if (!title.isNullOrBlank()) return searchWithFallback(context, title)
            return emptyList()
        }
        return searchWithFallback(context, text)
    }

    /** Plain directory search first; the local model only rewrites vague input into a better query. */
    private suspend fun searchWithFallback(context: Context, term: String): List<Candidate> {
        val direct = runCatching { Net.searchDirectory(term) }.getOrDefault(emptyList())
        if (direct.isNotEmpty() || !LocalLlm.isReady(context)) return direct
        val rewritten = runCatching {
            LocalLlm.complete(
                context,
                "You turn a person's description of a podcast into a short search query of the most likely show title " +
                    "or distinctive keywords. Reply with only the query, no quotes, no explanation.",
                term, temperature = 0.1,
            ).lines().first().trim().trim('"')
        }.getOrNull()
        return if (rewritten.isNullOrBlank() || rewritten.equals(term, true)) emptyList()
        else runCatching { Net.searchDirectory(rewritten) }.getOrDefault(emptyList())
    }

    private fun pageTitle(html: String): String? =
        Regex("(?is)<title[^>]*>(.*?)</title>").find(html)?.groupValues?.get(1)
            ?.replace(Regex("\\s+"), " ")?.substringBefore(" | ")?.substringBefore(" - ")?.substringBefore(" on Spotify")
            ?.replace("&amp;", "&")?.trim()
}

/** Summaries, written on the phone from the transcript (or show notes when there is none). */
object Summarizer {
    private const val WINDOW = 7000
    private const val MAX_WINDOWS = 6
    private const val SYSTEM = "You summarize podcast episodes. Be faithful to the text and do not add facts. " +
        "Write 3 to 5 plain sentences, then a short bullet list of key topics. No preamble."

    suspend fun summarize(context: Context, store: Store, ep: Episode): String {
        val text = store.transcriptText(ep.id).ifBlank { ep.title + ". " + ep.description }
        val windows = text.chunked(WINDOW).let { w ->
            if (w.size <= MAX_WINDOWS) w else (0 until MAX_WINDOWS).map { w[it * (w.size - 1) / (MAX_WINDOWS - 1)] }
        }
        val parts = windows.map { LocalLlm.complete(context, SYSTEM, "Summarize this part of the episode \"${ep.title}\":\n\n$it") }
        val summary = if (parts.size == 1) parts[0] else LocalLlm.complete(
            context, SYSTEM,
            "These are summaries of consecutive parts of one episode. Merge them into one summary " +
                "(3 to 5 sentences, then key topics). Do not mention parts or merging.\n\n" + parts.joinToString("\n\n---\n\n"),
        )
        store.setSummary(ep.id, summary)
        return summary
    }
}

data class Source(val number: Int, val episode: Episode, val startS: Double, val text: String)
data class Answer(val text: String, val sources: List<Source>)

/** Ask across everything the phone has text for. Retrieval is keyword (BM25); the model only writes the answer. */
object Ask {
    suspend fun ask(context: Context, store: Store, question: String): Answer {
        val chunks = store.allChunks()
        val hits = Bm25.rank(question, chunks.map { it.text }, topK = 5)
        if (hits.isEmpty()) return Answer("I could not find anything about that in the episodes on this phone.", emptyList())

        val eps = store.searchable().associateBy { it.id }
        val sources = hits.mapIndexedNotNull { i, idx ->
            val c = chunks[idx]
            eps[c.episodeId]?.let { Source(i + 1, it, c.startS, c.text.take(900)) }
        }
        val evidence = sources.joinToString("\n\n") { "[${it.number}] (${it.episode.title})\n${it.text}" }
        val reply = LocalLlm.complete(
            context,
            "You answer questions about a person's podcast episodes using ONLY the numbered excerpts provided. " +
                "If they do not contain the answer, say you could not find it. Do not invent facts. " +
                "Answer in at most 4 short sentences and cite excerpt numbers like [1] after the claims they support.",
            "Question: $question\n\nExcerpts:\n$evidence",
        )
        return Answer(reply, sources)
    }
}
