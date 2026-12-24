package app.recall.pods.ai

import kotlin.math.ln

/** Small BM25 over a handful of thousand chunks: enough for the episodes kept on a phone. */
object Bm25 {
    private val stop = setOf(
        "the", "a", "an", "and", "or", "of", "to", "in", "on", "is", "are", "was", "were", "it", "that", "this",
        "what", "who", "how", "why", "when", "do", "does", "did", "about", "with", "for", "from", "have", "has",
        "my", "i", "you", "we", "they", "be", "as", "at", "by", "me", "said", "say", "podcasts", "podcast",
    )

    private val tokenPattern = Regex("[a-z0-9']+")
    private val stopByLength: Array<List<String>> =
        Array(stop.maxOf { it.length } + 1) { len -> stop.filter { it.length == len } }

    fun tokens(s: String): List<String> =
        tokenPattern.findAll(s.lowercase()).map { it.value }.filter { it !in stop && it.length > 1 }.toList()

    /**
     * Counts the tokens of [text] exactly as [tokens] does, and adds to [hits] how often each of [terms]
     * (tokens themselves) occurs. Plain ASCII text is scanned in place, without building strings, because
     * lowercasing it only changes A to Z; any other text goes through [tokens].
     */
    internal fun count(text: String, terms: List<String>, hits: IntArray): Int {
        for (c in text) if (c.code >= 0x80) {
            val toks = tokens(text)
            for (t in toks) { val k = terms.indexOf(t); if (k >= 0) hits[k]++ }
            return toks.size
        }
        var count = 0
        var i = 0
        while (i < text.length) {
            if (!isTokenChar(text[i])) { i++; continue }
            val start = i
            while (i < text.length && isTokenChar(text[i])) i++
            val len = i - start
            if (len < 2 || (len < stopByLength.size && stopByLength[len].any { text.regionMatches(start, it, 0, len, ignoreCase = true) })) continue
            count++
            for (k in terms.indices) {
                if (terms[k].length == len && text.regionMatches(start, terms[k], 0, len, ignoreCase = true)) hits[k]++
            }
        }
        return count
    }

    private fun isTokenChar(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '\''

    /** Returns indexes of [docs] ranked best-first (only docs matching at least one query term). */
    fun rank(query: String, docs: List<String>, topK: Int = 6, k1: Double = 1.2, b: Double = 0.75): List<Int> {
        val scorer = Scorer(query, k1, b)
        docs.forEachIndexed { i, d -> scorer.add(i.toLong(), d) }
        return scorer.top(topK).map { it.toInt() }
    }

    /**
     * Scores documents one at a time, so a large library never has to be in memory at once. Only the
     * term counts of documents that match the query are kept; the rest just count toward the average
     * length. Results equal [rank] over the same documents in the same order.
     */
    class Scorer(query: String, private val k1: Double = 1.2, private val b: Double = 0.75) {
        private val q = tokens(query).distinct()
        private val ids = ArrayList<Long>()
        private val lengths = ArrayList<Int>()
        private val counts = ArrayList<IntArray>()
        private val df = IntArray(q.size)
        private val scratch = IntArray(q.size)
        private var n = 0
        private var totalLength = 0L

        val isEmpty: Boolean get() = q.isEmpty()

        fun add(id: Long, text: String) {
            if (q.isEmpty()) return
            scratch.fill(0)
            val len = count(text, q, scratch)
            n++
            totalLength += len
            if (scratch.all { it == 0 }) return
            val f = scratch.copyOf()
            for (k in q.indices) if (f[k] > 0) df[k]++
            ids += id; lengths += len; counts += f
        }

        /** Ids of the best [topK] documents, best first. */
        fun top(topK: Int): List<Long> {
            if (n == 0 || ids.isEmpty()) return emptyList()
            val avg = (totalLength.toDouble() / n).coerceAtLeast(1.0)
            val idf = DoubleArray(q.size) { ln(1 + (n - df[it] + 0.5) / (df[it] + 0.5)) }
            return ids.indices.map { i ->
                var score = 0.0
                val len = lengths[i].toDouble()
                for (k in q.indices) {
                    val f = counts[i][k]
                    if (f == 0) continue
                    score += idf[k] * (f * (k1 + 1)) / (f + k1 * (1 - b + b * len / avg))
                }
                i to score
            }.filter { it.second > 0 }.sortedByDescending { it.second }.take(topK).map { ids[it.first] }
        }
    }
}
