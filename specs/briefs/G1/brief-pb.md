# Write one file: `app/src/main/java/app/recall/pods/ai/PromptBudget.kt`

Your whole answer is ONE complete FILE block for this path, with every function body implemented. No other
files, no EDIT blocks, nothing left empty. `ai/Features.kt` (attached for context) already calls this object:
`PromptBudget.FORMAT_TOKENS`, `MIN_PIECE_TOKENS`, `replyTokens`, `estimateTokens`, `takeTokens`, `takeChars`, `split`.

## 1. New file `ai/PromptBudget.kt` (package `app.recall.pods.ai`)
```kotlin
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
    fun replyTokens(contextTokens: Int): Int

    /** Estimated tokens in [text]. */
    fun estimateTokens(text: String): Int

    /** The longest start of [text] whose estimate is at most [maxTokens] ("" when maxTokens <= 0). */
    fun takeTokens(text: String, maxTokens: Int): String

    /** The first [maxChars] characters of [text], one shorter if that would end on a high surrogate. */
    fun takeChars(text: String, maxChars: Int): String

    /**
     * Splits [text] into consecutive pieces, each at most [maxChars] characters and [maxTokens] estimated
     * tokens, that join back to exactly [text]. Returns an empty list for "". Never splits a surrogate
     * pair. Always makes progress: if not even one code point fits, that piece is one code point.
     */
    fun split(text: String, maxChars: Int, maxTokens: Int): List<String>
}
```
Estimate rule, counted per Unicode code point (iterate with `codePointAt` and `Character.charCount`), in
thirds of a token: code point < 0x80 → 1 (three ASCII characters per token); < 0x800 → 3 (one token);
anything else → 6 (two tokens). `estimateTokens` = ceil(thirds / 3), computed in `Long`, capped at
`Int.MAX_VALUE`. `takeTokens` keeps adding code points while the running thirds stay <= `maxTokens * 3L`,
so `estimateTokens(takeTokens(t, n)) <= n` always. `split` repeatedly takes
`takeTokens(takeChars(rest, maxChars), maxTokens)` (or one code point if that is empty) from the rest.

