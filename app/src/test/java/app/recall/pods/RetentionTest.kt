package app.recall.pods

import app.recall.pods.policy.EpState
import app.recall.pods.policy.Retention
import org.junit.Assert.assertEquals
import org.junit.Test

class RetentionTest {
    private val day = 86_400_000L
    private val now = 100 * day
    private fun ep(id: Long, age: Long, dl: Boolean = false, played: Boolean = false, playedAgo: Long? = null, kept: Boolean = false) =
        EpState(id, now - age * day, dl, played, playedAgo?.let { now - it * day }, kept)

    @Test fun downloadsNewestUnplayedOnly() {
        val eps = listOf(ep(1, 10), ep(2, 5), ep(3, 1), ep(4, 0, played = true))
        val p = Retention.plan(eps, keepLatest = 3, autoDelete = true, graceMs = day, now = now)
        assertEquals(setOf(3L, 2L), p.download.toSet())   // 4,3,2 are the newest three; 4 is played
        assertEquals(emptyList<Long>(), p.delete)
    }

    @Test fun deletesEpisodesThatFellOutOfTheNewestN() {
        val eps = listOf(ep(1, 10, dl = true), ep(2, 5, dl = true), ep(3, 1, dl = true))
        val p = Retention.plan(eps, keepLatest = 2, autoDelete = true, graceMs = day, now = now)
        assertEquals(listOf(1L), p.delete)
    }

    @Test fun playedEpisodeSurvivesUntilGracePasses() {
        val fresh = ep(1, 1, dl = true, played = true, playedAgo = 0)
        val stale = ep(2, 2, dl = true, played = true, playedAgo = 3)
        val p = Retention.plan(listOf(fresh, stale), keepLatest = 5, autoDelete = true, graceMs = day, now = now)
        assertEquals(listOf(2L), p.delete)
    }

    @Test fun keptEpisodesAreNeverDeleted() {
        val eps = listOf(ep(1, 50, dl = true, kept = true), ep(2, 40, dl = true, played = true, playedAgo = 30, kept = true))
        val p = Retention.plan(eps, keepLatest = 1, autoDelete = true, graceMs = day, now = now)
        assertEquals(emptyList<Long>(), p.delete)
    }

    @Test fun autoDeleteOffDeletesNothingButStillDownloads() {
        val eps = listOf(ep(1, 50, dl = true), ep(2, 0))
        val p = Retention.plan(eps, keepLatest = 1, autoDelete = false, graceMs = day, now = now)
        assertEquals(emptyList<Long>(), p.delete); assertEquals(listOf(2L), p.download)
    }

    @Test fun keepLatestZeroDownloadsNothing() {
        val p = Retention.plan(listOf(ep(1, 1)), keepLatest = 0, autoDelete = true, graceMs = day, now = now)
        assertEquals(emptyList<Long>(), p.download)
    }
}
