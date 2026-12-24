# Write one file: `app/src/test/java/app/recall/pods/PromptBudgetTest.kt`

Your whole answer is ONE complete FILE block for this path, implementing every test listed below. No other
files, no EDIT blocks, nothing left empty. The code under test is attached: `ai/PromptBudget.kt` and
`ai/Features.kt` (`Summarizer.SYSTEM`, `chunkPrompt`, `planWindows`, `mergePrompt`, `windowCharsForContext`;
`Ask.SYSTEM`, `buildPrompt`, `planPrompt`, `excerptCharsForContext`). They are `internal` in package
`app.recall.pods.ai`; the test is in package `app.recall.pods` of the same module, so import them
(`app.recall.pods.ai.PromptBudget`, `app.recall.pods.ai.Summarizer`, `app.recall.pods.ai.Ask`).
Use JUnit 4 (`org.junit.Test`, `org.junit.Assert.*`). Give each assertion a message naming the context,
sample and title, so a failure says which case broke.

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

