package app.recall.pods.ai

/**
 * Prompt sizes in tokens, estimated on the safe side. Real tokenizers differ, so this counts more tokens
 * than English usually needs and more again for other scripts. It keeps prompts from overflowing; the
 * real tokenizer of each model is checked on a phone.
 */
internal object PromptBudget {
    /** Chat template markers, role names and separators the runtime adds around a prompt. */
    const val FORMAT_TOKENS = 48
    /** The smallest excerpt worth sending. */
    const val MIN_PIECE_TOKENS = 48

    /** Tokens kept free for the model's reply: 320 when contextTokens <= 1536, otherwise 512. */
    fun replyTokens(contextTokens: Int): Int =
        if (contextTokens <= 1536) 320 else 512

    /** Estimated tokens in [text]. */
    fun estimateTokens(text: String): Int {
        var thirds = 0L
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val cost = when {
                cp < 0x80 -> 1L
                cp < 0x800 -> 3L
                else -> 6L
            }
            thirds += cost
            i += Character.charCount(cp)
        }
        val tokens = (thirds + 2) / 3
        return if (tokens > Int.MAX_VALUE) Int.MAX_VALUE else tokens.toInt()
    }

    /** The longest start of [text] whose estimate is at most [maxTokens] ("" when maxTokens <= 0). */
    fun takeTokens(text: String, maxTokens: Int): String {
        if (maxTokens <= 0) return ""
        val limit = maxTokens.toLong() * 3L
        var thirds = 0L
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val cost = when {
                cp < 0x80 -> 1L
                cp < 0x800 -> 3L
                else -> 6L
            }
            if (thirds + cost > limit) break
            thirds += cost
            i += Character.charCount(cp)
        }
        return text.substring(0, i)
    }

    /** The first [maxChars] characters of [text], one shorter if that would end on a high surrogate. */
    fun takeChars(text: String, maxChars: Int): String {
        if (maxChars <= 0) return ""
        val end = maxChars.coerceAtMost(text.length)
        if (end > 0 && Character.isHighSurrogate(text[end - 1])) return text.substring(0, end - 1)
        return text.substring(0, end)
    }

    /**
     * Splits [text] into consecutive pieces, each at most [maxChars] characters and [maxTokens] estimated
     * tokens, that join back to exactly [text]. Returns an empty list for "". Never splits a surrogate
     * pair. Always makes progress: if not even one code point fits, that piece is one code point.
     */
    fun split(text: String, maxChars: Int, maxTokens: Int): List<String> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        var rest = text
        while (rest.isNotEmpty()) {
            var piece = takeTokens(takeChars(rest, maxChars), maxTokens)
            if (piece.isEmpty()) {
                // Not even one code point fits within the budget; take one code point to make progress.
                val cp = rest.codePointAt(0)
                piece = rest.substring(0, Character.charCount(cp))
            }
            result.add(piece)
            rest = rest.substring(piece.length)
        }
        return result
    }
}
