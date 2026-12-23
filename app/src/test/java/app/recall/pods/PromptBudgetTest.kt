package app.recall.pods

import app.recall.pods.ai.Ask
import app.recall.pods.ai.PromptBudget
import app.recall.pods.ai.Summarizer
import org.junit.Assert.*
import org.junit.Test

class PromptBudgetTest {

    // ── helpers �───────────────────────────────────────────────────────────────

    private fun fits(ctx: Int, system: String, prompt: String): Boolean =
        PromptBudget.estimateTokens(system) +
            PromptBudget.estimateTokens(prompt) +
            PromptBudget.FORMAT_TOKENS +
            PromptBudget.replyTokens(ctx) <= ctx

    private fun fitsAsk(ctx: Int, prompt: String): Boolean =
        fits(ctx, Ask.SYSTEM, prompt)

    private fun fitsSum(ctx: Int, prompt: String): Boolean =
        fits(ctx, Summarizer.SYSTEM, prompt)

    // ── sample texts ──────────────────────────────────────────────────────────

    private val english: String =
        "The quick brown fox jumps over the lazy dog near the riverbank. ".repeat(740)

    private val chinese: String =
        "今天天气真好我们一起去公园散步吧。".repeat(1000)

    private val hindi: String =
        "आज मौसम बहुत अच्छा है चलो बाघिर जाएँ।".repeat(1000)

    private val russian: String =
        "Сегодня хорошая погода давайте пойдём в парк. ".repeat(770)

    private val mixed: String =
        "Hello world 你好世界 🎙️😀 ".repeat(2500)

    private val longTitle: String =
        "A very long episode title ".repeat(30)

    private val contexts = listOf(1280, 2048, 4096, 8192)

    private val samples = mapOf(
        "english" to english,
        "chinese" to chinese,
        "hindi" to hindi,
        "russian" to russian,
        "mixed" to mixed,
    )

    private val titles = mapOf(
        "short" to "Short title",
        "long" to longTitle,
    )

    // ── estimateTokens ────────────────────────────────────────────────────────

    @Test
    fun estimateTokens_emptyString() {
        assertEquals("estimateTokens(\"\") should be 0", 0, PromptBudget.estimateTokens(""))
    }

    @Test
    fun estimateTokens_abc() {
        assertEquals("estimateTokens(\"abc\") should be 1", 1, PromptBudget.estimateTokens("abc"))
    }

    @Test
    fun estimateTokens_abcd() {
        assertEquals("estimateTokens(\"abcd\") should be 2", 2, PromptBudget.estimateTokens("abcd"))
    }

    @Test
    fun estimateTokens_chinese() {
        assertEquals("estimateTokens(\"你好\") should be 4", 4, PromptBudget.estimateTokens("你好"))
    }

    @Test
    fun estimateTokens_emoji() {
        assertEquals("estimateTokens(\"😀\") should be 2", 2, PromptBudget.estimateTokens("😀"))
    }

    @Test
    fun estimateTokens_accented() {
        assertEquals("estimateTokens(\"é\") should be 1", 1, PromptBudget.estimateTokens("é"))
    }

    // ── takeTokens ────────────────────────────────────────────────────────────

    @Test
    fun takeTokens_neverSplitsSurrogatePair() {
        val result = PromptBudget.takeTokens("a😀b", 2)
        assertEquals("takeTokens(\"a😀b\", 2) should be \"a\" (no split surrogate)", "a", result)
    }

    @Test
    fun takeTokens_estimateNeverExceedsLimit() {
        for ((name, sample) in samples) {
            for (n in listOf(1, 5, 10, 50, 100, 500, 1000)) {
                val taken = PromptBudget.takeTokens(sample, n)
                val est = PromptBudget.estimateTokens(taken)
                assertTrue(
                    "takeTokens($name, $n): estimateTokens should be <= $n but was $est",
                    est <= n,
                )
                assertTrue(
                    "takeTokens($name, $n): result should be a prefix of sample",
                    sample.startsWith(taken),
                )
            }
        }
    }

    // ── split ─────────────────────────────────────────────────────────────────

    @Test
    fun split_piecesJoinBackToOriginal() {
        for ((name, sample) in samples) {
            val pieces = PromptBudget.split(sample, 500, 200)
            val rejoined = pieces.joinToString("")
            assertEquals("split($name): pieces should join back to original", sample, rejoined)
        }
    }

    @Test
    fun split_everyPieceWithinLimits() {
        for ((name, sample) in samples) {
            val pieces = PromptBudget.split(sample, 500, 200)
            for ((idx, piece) in pieces.withIndex()) {
                assertTrue(
                    "split($name): piece $idx chars should be <= 500 but was ${piece.length}",
                    piece.length <= 500,
                )
                assertTrue(
                    "split($name): piece $idx tokens should be <= 200 but was ${PromptBudget.estimateTokens(piece)}",
                    PromptBudget.estimateTokens(piece) <= 200,
                )
            }
        }
    }

    @Test
    fun split_noPieceStartsWithLowSurrogate() {
        for ((name, sample) in samples) {
            val pieces = PromptBudget.split(sample, 500, 200)
            for ((idx, piece) in pieces.withIndex()) {
                if (piece.isNotEmpty()) {
                    val firstChar = piece[0]
                    assertFalse(
                        "split($name): piece $idx starts with a low surrogate",
                        Character.isLowSurrogate(firstChar),
                    )
                }
            }
        }
    }

    @Test
    fun split_emptyStringReturnsEmptyList() {
        val result = PromptBudget.split("", 10, 10)
        assertTrue("split(\"\", 10, 10) should return empty list", result.isEmpty())
    }

    @Test
    fun split_twoEmojiGivesTwoPieces() {
        val result = PromptBudget.split("😀😀", 10, 0)
        assertEquals("split(\"😀😀\", 10, 0) should give 2 pieces", 2, result.size)
    }

    // ── Summarizer: planWindows + chunkPrompt fit ────────────────────────────

    @Test
    fun summarizer_planWindowsFitForEveryContextAndSample() {
        for (ctx in contexts) {
            for ((sampleName, sample) in samples) {
                for ((titleName, title) in titles) {
                    val windows = Summarizer.planWindows(sample, ctx, title)
                    assertTrue(
                        "planWindows($sampleName, ctx=$ctx, title=$titleName): at most 6 windows but got ${windows.size}",
                        windows.size <= 6,
                    )
                    for ((wi, window) in windows.withIndex()) {
                        val prompt = Summarizer.chunkPrompt(title, window, whole = false)
                        assertTrue(
                            "planWindows($sampleName, ctx=$ctx, title=$titleName) window $wi: chunkPrompt should fit",
                            fitsSum(ctx, prompt),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun summarizer_mergePromptFitsForEveryContext() {
        val sampleList = samples.values.toList()
        for (ctx in contexts) {
            val parts = (0 until 6).map { sampleList[it % sampleList.size].take(3000) }
            val prompt = Summarizer.mergePrompt(parts, ctx)
            assertTrue(
                "mergePrompt with 6×3000-char parts at ctx=$ctx should fit",
                fitsSum(ctx, prompt),
            )
        }
    }

    // ── Summarizer: larger models keep today's windows ───────────────────────

    @Test
    fun summarizer_largerModelsKeepTodayWindows() {
        val text = english.take(9000)
        for (ctx in listOf(2048, 4096, 8192)) {
            val expected = text.chunked(Summarizer.windowCharsForContext(ctx))
            val actual = Summarizer.planWindows(text, ctx, "Short title")
            assertEquals(
                "planWindows(english.take(9000), ctx=$ctx, \"Short title\") should equal chunked windows",
                expected,
                actual,
            )
        }
    }

    // ── Ask: buildPrompt fits, excerpt count, citation markers ───────────────

    @Test
    fun ask_buildPromptFitsAndCitationsCorrect() {
        val shortQuestion = "What did they say about rainfall?"
        val longQuestion = english.take(5000)
        val questions = mapOf("short" to shortQuestion, "long" to longQuestion)

        for (ctx in contexts) {
            for ((sampleName, sample) in samples) {
                val candidates = (0 until 5).map { i ->
                    "Title $i" to sample.take(2000)
                }
                for ((qName, question) in questions) {
                    for ((titleName, title) in titles) {
                        val titledCandidates = candidates.map { (_, text) -> title to text }
                        val plan = Ask.planPrompt(question, titledCandidates, ctx)

                        // Excerpt count is 1..5
                        assertTrue(
                            "planPrompt($sampleName, ctx=$ctx, q=$qName, title=$titleName): " +
                                "excerpts.size should be 1..5 but was ${plan.excerpts.size}",
                            plan.excerpts.size in 1..5,
                        )

                        val prompt = Ask.buildPrompt(plan.question, titledCandidates.map { it.first }.zip(plan.excerpts))
                        assertTrue(
                            "buildPrompt($sampleName, ctx=$ctx, q=$qName, title=$titleName) should fit",
                            fitsAsk(ctx, prompt),
                        )

                        val size = plan.excerpts.size
                        for (n in 1..size) {
                            assertTrue(
                                "buildPrompt($sampleName, ctx=$ctx, q=$qName, title=$titleName): " +
                                    "prompt should contain \"[$n]\"",
                                prompt.contains("[$n]"),
                            )
                        }
                        assertFalse(
                            "buildPrompt($sampleName, ctx=$ctx, q=$qName, title=$titleName): " +
                                "prompt should NOT contain \"[${size + 1}]\"",
                            prompt.contains("[${size + 1}]"),
                        )
                    }
                }
            }
        }
    }

    // ── Ask: keeps today's excerpts for ordinary use ─────────────────────────

    @Test
    fun ask_keepsTodayExcerptsForOrdinaryUse() {
        val question = "What did they say about rainfall?"
        val candidates = (0 until 5).map { i -> "Title $i" to english.take(2000) }

        for (ctx in listOf(2048, 4096, 8192)) {
            val plan = Ask.planPrompt(question, candidates, ctx)
            assertEquals(
                "planPrompt(5 English candidates, ctx=$ctx): should keep all 5 excerpts",
                5,
                plan.excerpts.size,
            )
            val expectedChars = Ask.excerptCharsForContext(ctx)
            for ((idx, excerpt) in plan.excerpts.withIndex()) {
                assertEquals(
                    "planPrompt(5 English candidates, ctx=$ctx): excerpt $idx should equal " +
                        "candidate.take($expectedChars)",
                    candidates[idx].second.take(expectedChars),
                    excerpt,
                )
            }
        }
    }

    @Test
    fun ask_at1280KeepsAllFive() {
        val question = "What did they say about rainfall?"
        val candidates = (0 until 5).map { i -> "Title $i" to english.take(2000) }

        val plan = Ask.planPrompt(question, candidates, 1280)
        assertEquals(
            "planPrompt(5 English candidates, ctx=1280): should keep all 5 excerpts",
            5,
            plan.excerpts.size,
        )
    }
}
