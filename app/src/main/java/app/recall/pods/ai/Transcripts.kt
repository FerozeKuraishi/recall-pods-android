package app.recall.pods.ai

import app.recall.pods.model.Segment
import kotlin.math.ln

/** Parses SRT/WebVTT or plain text into timed segments, and chunks them for retrieval. */
object Transcripts {
    private val timeLine = Regex(
        "(\\d{1,2}:)?(\\d{1,2}):(\\d{2})[.,](\\d{1,3})\\s*-->\\s*(\\d{1,2}:)?(\\d{1,2}):(\\d{2})[.,](\\d{1,3})",
    )

    private fun seconds(h: String?, m: String, s: String, ms: String): Double =
        (h?.trimEnd(':')?.toIntOrNull() ?: 0) * 3600.0 + m.toInt() * 60 + s.toInt() + ms.padEnd(3, '0').toInt() / 1000.0

    fun parse(raw: String): List<Segment> {
        val text = raw.replace("\r\n", "\n").trim()
        if (!timeLine.containsMatchIn(text)) {
            return if (text.isBlank()) emptyList() else listOf(Segment(0.0, 0.0, text))
        }
        val out = mutableListOf<Segment>()
        for (block in text.split(Regex("\n\n+"))) {
            val lines = block.lines()
            val idx = lines.indexOfFirst { timeLine.containsMatchIn(it) }
            if (idx < 0) continue
            val m = timeLine.find(lines[idx])?.groupValues ?: continue
            val body = lines.drop(idx + 1).joinToString(" ") { it.replace(Regex("<[^>]+>"), "").trim() }.trim()
            if (body.isNotEmpty()) out += Segment(seconds(m[1], m[2], m[3], m[4]), seconds(m[5], m[6], m[7], m[8]), body)
        }
        return out
    }

    /** Groups consecutive segments into ~[targetChars] chunks, each remembering where it starts. */
    fun chunk(segments: List<Segment>, targetChars: Int = 1200): List<Pair<Double, String>> {
        val out = mutableListOf<Pair<Double, String>>()
        val cur = StringBuilder()
        var start = 0.0
        for (s in segments) {
            if (cur.isEmpty()) start = s.startS
            if (cur.isNotEmpty() && cur.length + s.text.length > targetChars) {
                out += start to cur.toString().trim(); cur.clear(); start = s.startS
            }
            // A single oversized segment (plain-text transcripts) is split on sentence-ish boundaries.
            if (s.text.length > targetChars) {
                s.text.chunked(targetChars).forEach { out += s.startS to it.trim() }
                continue
            }
            cur.append(s.text).append(' ')
        }
        if (cur.isNotBlank()) out += start to cur.toString().trim()
        return out
    }
}

/** Small BM25 over a handful of thousand chunks: enough for the episodes kept on a phone. */
object Bm25 {
    private val stop = setOf(
        "the", "a", "an", "and", "or", "of", "to", "in", "on", "is", "are", "was", "were", "it", "that", "this",
        "what", "who", "how", "why", "when", "do", "does", "did", "about", "with", "for", "from", "have", "has",
        "my", "i", "you", "we", "they", "be", "as", "at", "by", "me", "said", "say", "podcasts", "podcast",
    )

    fun tokens(s: String): List<String> =
        Regex("[a-z0-9']+").findAll(s.lowercase()).map { it.value }.filter { it !in stop && it.length > 1 }.toList()

    /** Returns indexes of [docs] ranked best-first (only docs matching at least one query term). */
    fun rank(query: String, docs: List<String>, topK: Int = 6, k1: Double = 1.2, b: Double = 0.75): List<Int> {
        val q = tokens(query).distinct()
        if (q.isEmpty() || docs.isEmpty()) return emptyList()
        val tokenized = docs.map { tokens(it) }
        val avg = tokenized.map { it.size }.average().coerceAtLeast(1.0)
        val df = q.associateWith { t -> tokenized.count { t in it } }
        val n = docs.size
        return tokenized.mapIndexed { i, toks ->
            var score = 0.0
            val len = toks.size.toDouble()
            for (t in q) {
                val f = toks.count { it == t }
                if (f == 0) continue
                val idf = ln(1 + (n - df.getValue(t) + 0.5) / (df.getValue(t) + 0.5))
                score += idf * (f * (k1 + 1)) / (f + k1 * (1 - b + b * len / avg))
            }
            i to score
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(topK).map { it.first }
    }
}
