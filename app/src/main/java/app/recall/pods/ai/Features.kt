package app.recall.pods.ai

import android.content.Context
import app.recall.pods.data.Store
import app.recall.pods.feed.Net
import app.recall.pods.feed.ResponseTooLarge
import app.recall.pods.model.Candidate
import app.recall.pods.model.Chunk
import app.recall.pods.model.Episode
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

object Discover {
    private val appleId = Regex("/id(\\d{5,})")

    /**
     * An empty list means the directory answered and had nothing. If the last thing tried could not
     * be reached, that failure is thrown so the screen can offer to try again.
     */
    suspend fun find(context: Context, input: String): List<Candidate> {
        val text = input.trim()
        if (text.isEmpty()) return emptyList()

        if (text.startsWith("http", ignoreCase = true)) {
            // 1) It might be a feed itself.
            attempt { Net.fetchFeed(text) }.onSuccess { feed ->
                return listOf(Candidate(feed.title, feed.author, text, feed.artUrl))
            }.onFailure { e ->
                // Too large is final: loading it again as a web page would only download more of it.
                if (e is ResponseTooLarge) throw e
            }
            // 2) An Apple Podcasts link carries the directory id.
            appleId.find(text)?.let { m ->
                val hits = attempt { Net.lookupById(m.groupValues[1]) }.getOrDefault(emptyList())
                if (hits.isNotEmpty()) return hits
            }
            // 3) Any other page (Spotify, a show's website): use its title as the search term.
            val title = pageTitle(Net.getString(text))
            return if (title.isNullOrBlank()) emptyList() else searchWithFallback(context, title)
        }
        return searchWithFallback(context, text)
    }

    /** Plain directory search first; the model only rewrites vague input into a better query. */
    private suspend fun searchWithFallback(context: Context, term: String): List<Candidate> {
        val direct = attempt { Net.searchDirectory(term) }
        if (!direct.getOrNull().isNullOrEmpty()) return firstHits(direct)
        val ai = AiRuntime.session(context)
        if (!ai.isReady()) return firstHits(direct)
        val rewritten = attempt {
            ai.complete(
                "You turn a person's description of a podcast into a short search query of the most likely show title " +
                    "or distinctive keywords. Reply with only the query, no quotes, no explanation.",
                term, temperature = 0.1, fast = true,
            ).lines().first().trim().trim('"')
        }.getOrNull()
        return if (rewritten.isNullOrBlank() || rewritten.equals(term, true)) firstHits(direct)
        else firstHits(direct, attempt { Net.searchDirectory(rewritten) })
    }

    /** The first search that found something, otherwise the outcome of the last one. */
    internal fun <T> firstHits(direct: Result<List<T>>, fallback: Result<List<T>>? = null): List<T> =
        direct.getOrNull()?.ifEmpty { null } ?: (fallback ?: direct).getOrThrow()

    /** Like runCatching, but lets cancellation through. */
    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun pageTitle(html: String): String? =
        Regex("(?is)<title[^>]*>(.*?)</title>")
            .find(html)
            ?.groupValues
            ?.get(1)
            ?.replace(Regex("\\s+"), " ")
            ?.substringBefore(" | ")
            ?.substringBefore(" - ")
            ?.substringBefore(" on Spotify")
            ?.replace("&amp;", "&")
            ?.trim()
}

/** Summaries, written on the phone from the transcript (or show notes when there is none). */
object Summarizer {
    private const val MAX_WINDOWS = 6
    internal const val SYSTEM = "You summarize podcast episodes. Be faithful to the text and do not add facts. " +
        "Write 3 to 5 plain sentences, then a short bullet list of key topics. No preamble."

    /** The character cap for one window, unchanged for larger models. [windowTokensFor] decides what fits. */
    internal fun windowCharsForContext(contextTokens: Int): Int =
        (contextTokens.coerceIn(1968, 4518) - 768) * 2

    private const val MAX_TITLE_TOKENS = 40

    /** The prompt for one window. The title is cut to [MAX_TITLE_TOKENS] estimated tokens. */
    internal fun chunkPrompt(title: String, chunk: String, whole: Boolean): String {
        val t = PromptBudget.takeTokens(title, MAX_TITLE_TOKENS)
        return if (whole) "Summarize this episode \"$t\":\n\n$chunk"
        else "Summarize this part of the episode \"$t\":\n\n$chunk"
    }

    /** Estimated tokens left for transcript text in one window prompt, never below MIN_PIECE_TOKENS. */
    internal fun windowTokensFor(contextTokens: Int, title: String): Int =
        (contextTokens - PromptBudget.replyTokens(contextTokens) - PromptBudget.FORMAT_TOKENS
            - PromptBudget.estimateTokens(SYSTEM) - PromptBudget.estimateTokens(chunkPrompt(title, "", whole = false)))
            .coerceAtLeast(PromptBudget.MIN_PIECE_TOKENS)

    /** The windows to summarize: pieces that fit, at most MAX_WINDOWS of them spread across the text. */
    internal fun planWindows(text: String, contextTokens: Int, title: String): List<String> {
        val pieces = PromptBudget.split(text, windowCharsForContext(contextTokens), windowTokensFor(contextTokens, title))
        return if (pieces.size <= MAX_WINDOWS) pieces
        else (0 until MAX_WINDOWS).map { pieces[it * (pieces.size - 1) / (MAX_WINDOWS - 1)] }
    }

    private const val MERGE_INSTRUCTION = "These are summaries of consecutive parts of one episode. Merge them into one summary " +
        "(3 to 5 sentences, then key topics). Do not mention parts or merging.\n\n"
    private const val MERGE_SEPARATOR = "\n\n---\n\n"

    /** The final merge prompt. Each part is trimmed and cut to an equal share of the space left. */
    internal fun mergePrompt(parts: List<String>, contextTokens: Int): String {
        val available = (contextTokens - PromptBudget.replyTokens(contextTokens) - PromptBudget.FORMAT_TOKENS
            - PromptBudget.estimateTokens(SYSTEM) - PromptBudget.estimateTokens(MERGE_INSTRUCTION)
            - PromptBudget.estimateTokens(MERGE_SEPARATOR) * (parts.size - 1).coerceAtLeast(0))
        val each = (available / parts.size.coerceAtLeast(1)).coerceAtLeast(0)
        return MERGE_INSTRUCTION + parts.joinToString(MERGE_SEPARATOR) { PromptBudget.takeTokens(it.trim(), each) }
    }

    /** Streams progressive summary text and persists the final summary in [store]. */
    fun summarizeStream(context: Context, store: Store, ep: Episode): Flow<String> = flow {
        val text = withContext(Dispatchers.IO) { store.transcriptText(ep.id) }.ifBlank { ep.title + ". " + ep.description }
        // Every part of this summary goes to the provider chosen when it started.
        val ai = AiRuntime.session(context)
        val windows = planWindows(text, ai.contextTokens, ep.title)
        var finalSummary = ""
        if (windows.size == 1) {
            ai.streamComplete(
                CompletionRequest(SYSTEM, chunkPrompt(ep.title, windows[0], whole = true)),
            ).collect { partial ->
                finalSummary = partial
                emit(partial)
            }
        } else {
            val parts = windows.mapIndexed { idx, chunk ->
                emit("Reading part ${idx + 1} of ${windows.size}…")
                ai.complete(SYSTEM, chunkPrompt(ep.title, chunk, whole = false), fast = true)
            }
            ai.streamComplete(
                CompletionRequest(SYSTEM, mergePrompt(parts, ai.contextTokens)),
            ).collect { partial ->
                finalSummary = partial
                emit(partial)
            }
        }
        // One write, after the model finished. Failures before this leave the saved summary alone.
        val toSave = summaryToSave(finalSummary) ?: throw IOException("The model returned an empty summary.")
        withContext(Dispatchers.IO) { store.saveSummary(ep, toSave) }
    }

    internal fun summaryToSave(text: String): String? = text.trim().ifEmpty { null }

    suspend fun summarize(context: Context, store: Store, ep: Episode): String {
        var last = ""
        summarizeStream(context, store, ep).collect { last = it }
        return last
    }
}

data class Source(val number: Int, val episode: Episode, val startS: Double, val text: String)
data class Answer(val text: String, val sources: List<Source>)

/** Ask across everything the phone has text for. Retrieval is keyword (BM25); the model only writes the answer. */
object Ask {
    internal const val SYSTEM = "You answer questions about a person's podcast episodes using ONLY the numbered excerpts provided. " +
        "If they do not contain the answer, say you could not find it. Do not invent facts. " +
        "Answer in at most 4 short sentences and cite excerpt numbers like [1] after the claims they support."
    internal const val TOP_K = 5
    private const val MAX_SOURCE_TITLE_TOKENS = 30

    internal fun excerptCharsForContext(contextTokens: Int): Int =
        if (contextTokens <= 2048) 450 else if (contextTokens <= 4096) 700 else 900

    /** The question as sent, and the excerpt text for each of the first excerpts.size candidates, in order. */
    internal data class AskPlan(val question: String, val excerpts: List<String>)

    /** How one excerpt is introduced: "[number] (title)\n", the title cut to MAX_SOURCE_TITLE_TOKENS. */
    internal fun header(number: Int, title: String): String =
        "[$number] (${PromptBudget.takeTokens(title, MAX_SOURCE_TITLE_TOKENS)})\n"

    /** The user prompt. Excerpt i (0-based) is numbered i + 1, so citations match the sources shown. */
    internal fun buildPrompt(question: String, titledExcerpts: List<Pair<String, String>>): String =
        "Question: $question\n\nExcerpts:\n" + titledExcerpts.mapIndexed { i, (t, x) -> header(i + 1, t) + x }.joinToString("\n\n")

    /**
     * Fits the question and as many of [candidates] (title to text, best first) as the context allows.
     * Uses the most excerpts that each still get at least MIN_PIECE_TOKENS; always at least one when there
     * are candidates.
     */
    internal fun planPrompt(question: String, candidates: List<Pair<String, String>>, contextTokens: Int): AskPlan {
        val q = PromptBudget.takeTokens(question.trim(), contextTokens / 5)
        if (candidates.isEmpty()) return AskPlan(q, emptyList())
        val available = (contextTokens - PromptBudget.replyTokens(contextTokens) - PromptBudget.FORMAT_TOKENS
            - PromptBudget.estimateTokens(SYSTEM) - PromptBudget.estimateTokens(buildPrompt(q, emptyList())))
        val maxChars = excerptCharsForContext(contextTokens)
        for (k in candidates.size downTo 1) {
            val headers = ((0 until k).sumOf { PromptBudget.estimateTokens(header(it + 1, candidates[it].first)) }
                + PromptBudget.estimateTokens("\n\n") * (k - 1))
            val each = (available - headers) / k
            if (each >= PromptBudget.MIN_PIECE_TOKENS || k == 1) {
                return AskPlan(q, candidates.take(k).map { (_, text) ->
                    PromptBudget.takeTokens(PromptBudget.takeChars(text, maxChars), each.coerceAtLeast(0))
                })
            }
        }
        // Unreachable: k == 1 always satisfies the condition.
        return AskPlan(q, emptyList())
    }

    /** Emits sources immediately, then streams updated [Answer] snapshots as tokens arrive. */
    fun askStream(context: Context, store: Store, question: String): Flow<Answer> = flow {
        val hits = retrieve(store, question, topK = TOP_K)
        if (hits.isEmpty()) {
            emit(Answer("I could not find anything about that in the episodes on this phone.", emptyList()))
            return@flow
        }

        val ai = AiRuntime.session(context)
        val plan = planPrompt(question, hits.map { (c, ep) -> ep.title to c.text }, ai.contextTokens)
        val sources = plan.excerpts.mapIndexed { i, text -> Source(i + 1, hits[i].second, hits[i].first.startS, text) }
        emit(Answer("", sources))
        val prompt = buildPrompt(plan.question, sources.map { it.episode.title to it.text })

        ai.streamComplete(CompletionRequest(SYSTEM, prompt)).collect { partial ->
            emit(Answer(partial, sources))
        }
    }

    private const val PAGE = 2000

    /**
     * The best [topK] excerpts and their episodes. The database is read a page at a time on the IO
     * threads and scored on the CPU threads, never on the main thread, and only the scores of
     * matching excerpts are kept between pages.
     */
    internal suspend fun retrieve(store: Store, question: String, topK: Int): List<Pair<Chunk, Episode>> {
        val scorer = Bm25.Scorer(question)
        if (scorer.isEmpty) return emptyList()
        var afterEpisode = -1L
        var afterId = -1L
        while (true) {
            val page = withContext(Dispatchers.IO) { store.chunkTextPage(afterEpisode, afterId, PAGE) }
            if (page.isEmpty()) break
            withContext(Dispatchers.Default) { page.forEach { scorer.add(it.id, it.text) } }
            afterEpisode = page.last().episodeId
            afterId = page.last().id
            if (page.size < PAGE) break
        }
        val top = withContext(Dispatchers.Default) { scorer.top(topK) }
        if (top.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            val chunks = store.chunksById(top)
            val eps = store.searchableById(chunks.values.map { it.episodeId }.toSet())
            top.mapNotNull { id -> chunks[id]?.let { c -> eps[c.episodeId]?.let { c to it } } }
        }
    }

    suspend fun ask(context: Context, store: Store, question: String): Answer {
        var last = Answer("", emptyList())
        askStream(context, store, question).collect { last = it }
        return last
    }
}
