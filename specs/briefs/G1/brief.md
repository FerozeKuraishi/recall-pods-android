# Ticket G1 · Give small models (1,280 tokens) a safe prompt budget

Recall Pods sends prompts to an on-device model whose whole context (prompt + reply) is `contextTokens`
(`AiSession.contextTokens`). The IBM Granite 350M model will have only 1,280 tokens. Today:
- `Summarizer.windowCharsForContext` clamps the context to at least 1,968 tokens, so a 1,280-token model
  gets 2,400-character windows as if it had 1,968, and nothing reserves room for the reply.
- The final merge of part summaries is not bounded at all.
- `Ask` always sends 5 excerpts of a fixed character size, a question of any length and titles of any length.
- Everything counts characters, so text in other scripts (Chinese, Hindi, Russian…) can need far more
  tokens than characters suggest.

Make every prompt fit by a conservative token estimate, while keeping today's behavior for ordinary English
text on models with 2,048 tokens or more.

Paths are relative to the repo root; Kotlin sources live in `app/src/main/java/app/recall/pods/`.
Create `ai/PromptBudget.kt` and `app/src/test/java/app/recall/pods/PromptBudgetTest.kt` with FILE blocks.
Change `ai/Features.kt` with EDIT blocks only (leave `Discover` and `Ask.retrieve` untouched).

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

## 2. `ai/Features.kt` · `object Summarizer`
a. Make the system prompt `internal const val SYSTEM` (same text) so tests can use it.
b. Keep `windowCharsForContext` exactly as it is (its existing test must still pass), but replace its two
   doc comments with one: `/** The character cap for one window, unchanged for larger models. [windowTokensFor] decides what fits. */`
c. Add:
   ```kotlin
   private const val MAX_TITLE_TOKENS = 40

   /** The prompt for one window. The title is cut to [MAX_TITLE_TOKENS] estimated tokens. */
   internal fun chunkPrompt(title: String, chunk: String, whole: Boolean): String
   // whole = true:  "Summarize this episode \"$t\":\n\n$chunk"
   // whole = false: "Summarize this part of the episode \"$t\":\n\n$chunk"
   // where t = PromptBudget.takeTokens(title, MAX_TITLE_TOKENS)

   /** Estimated tokens left for transcript text in one window prompt, never below MIN_PIECE_TOKENS. */
   internal fun windowTokensFor(contextTokens: Int, title: String): Int
   // contextTokens - replyTokens(contextTokens) - FORMAT_TOKENS - estimateTokens(SYSTEM)
   //   - estimateTokens(chunkPrompt(title, "", whole = false)), coerced to at least MIN_PIECE_TOKENS

   /** The windows to summarize: pieces that fit, at most MAX_WINDOWS of them spread across the text. */
   internal fun planWindows(text: String, contextTokens: Int, title: String): List<String>
   // pieces = PromptBudget.split(text, windowCharsForContext(contextTokens), windowTokensFor(contextTokens, title))
   // then the same MAX_WINDOWS sampling as today: if (pieces.size <= MAX_WINDOWS) pieces
   //   else (0 until MAX_WINDOWS).map { pieces[it * (pieces.size - 1) / (MAX_WINDOWS - 1)] }

   private const val MERGE_INSTRUCTION = "These are summaries of consecutive parts of one episode. Merge them into one summary " +
       "(3 to 5 sentences, then key topics). Do not mention parts or merging.\n\n"
   private const val MERGE_SEPARATOR = "\n\n---\n\n"

   /** The final merge prompt. Each part is trimmed and cut to an equal share of the space left. */
   internal fun mergePrompt(parts: List<String>, contextTokens: Int): String
   // available = contextTokens - replyTokens - FORMAT_TOKENS - estimateTokens(SYSTEM)
   //   - estimateTokens(MERGE_INSTRUCTION) - estimateTokens(MERGE_SEPARATOR) * (parts.size - 1).coerceAtLeast(0)
   // each = (available / parts.size.coerceAtLeast(1)).coerceAtLeast(0)
   // MERGE_INSTRUCTION + parts.joinToString(MERGE_SEPARATOR) { PromptBudget.takeTokens(it.trim(), each) }
   ```
d. In `summarizeStream`, replace the `windowChars`/`windows` computation with
   `val windows = planWindows(text, ai.contextTokens, ep.title)`, the single-window prompt with
   `chunkPrompt(ep.title, windows[0], whole = true)`, each part prompt with
   `chunkPrompt(ep.title, chunk, whole = false)`, and the merge prompt with `mergePrompt(parts, ai.contextTokens)`.
   Everything else in `summarizeStream` (emits, the one save at the end, the empty-summary error) stays.

## 3. `ai/Features.kt` · `object Ask`
a. Move the system prompt into `internal const val SYSTEM` (same text). Add `internal const val TOP_K = 5`,
   `private const val MAX_SOURCE_TITLE_TOKENS = 30`. Keep `excerptCharsForContext` unchanged.
b. Add:
   ```kotlin
   /** The question as sent, and the excerpt text for each of the first excerpts.size candidates, in order. */
   internal data class AskPlan(val question: String, val excerpts: List<String>)

   /** How one excerpt is introduced: "[number] (title)\n", the title cut to MAX_SOURCE_TITLE_TOKENS. */
   internal fun header(number: Int, title: String): String

   /** The user prompt. Excerpt i (0-based) is numbered i + 1, so citations match the sources shown. */
   internal fun buildPrompt(question: String, titledExcerpts: List<Pair<String, String>>): String
   // "Question: $question\n\nExcerpts:\n" + titledExcerpts.mapIndexed { i, (t, x) -> header(i + 1, t) + x }.joinToString("\n\n")

   /**
    * Fits the question and as many of [candidates] (title to text, best first) as the context allows.
    * Uses the most excerpts that each still get at least MIN_PIECE_TOKENS; always at least one when there
    * are candidates.
    */
   internal fun planPrompt(question: String, candidates: List<Pair<String, String>>, contextTokens: Int): AskPlan
   ```
   `planPrompt`: `q = PromptBudget.takeTokens(question.trim(), contextTokens / 5)`;
   `available = contextTokens - replyTokens - FORMAT_TOKENS - estimateTokens(SYSTEM) - estimateTokens(buildPrompt(q, emptyList()))`;
   `maxChars = excerptCharsForContext(contextTokens)`. For `k` from `candidates.size` down to 1:
   `headers = sum of estimateTokens(header(i + 1, title_i)) for i < k, plus estimateTokens("\n\n") * (k - 1)`;
   `each = (available - headers) / k`; if `each >= MIN_PIECE_TOKENS || k == 1`, return
   `AskPlan(q, first k candidates mapped to PromptBudget.takeTokens(PromptBudget.takeChars(text, maxChars), each.coerceAtLeast(0)))`.
   With no candidates return `AskPlan(q, emptyList())`.
c. In `askStream`: `retrieve(store, question, topK = TOP_K)`; after `val ai = AiRuntime.session(context)`:
   ```kotlin
   val plan = planPrompt(question, hits.map { (c, ep) -> ep.title to c.text }, ai.contextTokens)
   val sources = plan.excerpts.mapIndexed { i, text -> Source(i + 1, hits[i].second, hits[i].first.startS, text) }
   emit(Answer("", sources))
   val prompt = buildPrompt(plan.question, sources.map { it.episode.title to it.text })
   ```
   and stream with `CompletionRequest(SYSTEM, prompt)`. The empty-hits early return stays.
d. Remove the unused `import androidx.compose.foundation.layout.size` at the top of Features.kt.

## 4. Tests: new file `PromptBudgetTest.kt` (JUnit 4, package `app.recall.pods`, JVM only)
Use helpers: `fun fits(ctx: Int, system: String, prompt: String) = PromptBudget.estimateTokens(system) +
PromptBudget.estimateTokens(prompt) + PromptBudget.FORMAT_TOKENS + PromptBudget.replyTokens(ctx) <= ctx`.
Sample texts, built in the test: `english` (a sentence of ordinary words repeated to ~40,000 chars),
`chinese` (a Chinese sentence repeated to ~20,000 chars), `hindi` (Devanagari, ~20,000 chars),
`russian` (Cyrillic, ~20,000 chars), `mixed` (English + Chinese + emoji "🎙️😀" repeated).
`longTitle` = "A very long episode title " repeated 30 times. `contexts = listOf(1280, 2048, 4096, 8192)`.
- Estimates: `estimateTokens("") == 0`, `("abc") == 1`, `("abcd") == 2`, `("你好") == 4`, `("😀") == 2`, `("é") == 1`.
- `takeTokens` never splits a surrogate pair (`takeTokens("a😀b", 2) == "a"`), and for every sample and
  several limits, `estimateTokens(takeTokens(s, n)) <= n` and the result is a prefix of `s`.
- `split`: for every sample, pieces join back to the sample, every piece is within both limits, no piece
  starts with a low surrogate; `split("", 10, 10)` is empty; `split("😀😀", 10, 0)` gives two pieces.
- Summaries: for every context and sample, with both `"Short title"` and `longTitle`, every window from
  `Summarizer.planWindows` fits with `Summarizer.chunkPrompt(title, w, whole = false)`; there are at most 6
  windows. `Summarizer.mergePrompt` of six parts of 3,000 characters each (use the samples) fits for every context.
- Larger models keep today's windows: for `english.take(9000)` and contexts 2048, 4096, 8192,
  `planWindows(text, ctx, "Short title") == text.chunked(Summarizer.windowCharsForContext(ctx))`.
- Ask: for every context, sample and both titles, with question = `"What did they say about rainfall?"`
  and also `english.take(5000)` as the question, and 5 candidates of 2,000 characters each:
  `buildPrompt(plan.question, titles.zip(plan.excerpts))` fits with `Ask.SYSTEM`; `plan.excerpts.size` is 1..5;
  the prompt contains "[n]" for every n in 1..size and not "[size + 1]".
- Ask keeps today's excerpts for ordinary use: at 2048, 4096 and 8192, with 5 English candidates of
  2,000 chars, short titles and the short question, all 5 are kept and each equals
  `candidate.take(Ask.excerptCharsForContext(ctx))`. At 1280 the same input keeps all 5.

Do not change any other behavior, text or file. Do not add dependencies.
