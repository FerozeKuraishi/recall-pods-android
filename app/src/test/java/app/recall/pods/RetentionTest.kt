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

    @Test fun customCountCanExceedTenAndIsNewestFirst() {
        val eps = (1L..30L).map { ep(it, it) }
        val p = Retention.plan(eps.reversed(), keepLatest = 25, autoDelete = true, graceMs = day, now = now)
        assertEquals((1L..25L).toList(), p.download)
    }

    @Test fun countLargerThanFeedDownloadsAvailableEpisodes() {
        val p = Retention.plan(listOf(ep(1, 1), ep(2, 2)), Int.MAX_VALUE, true, day, now)
        assertEquals(listOf(1L, 2L), p.download)
    }

    @Test fun allEpisodesIncludesTheArchiveAndFutureReleases() {
        val eps = listOf(ep(1, 500), ep(2, 20), ep(3, 0))
        val p = Retention.plan(eps, Retention.ALL_EPISODES, true, day, now)
        assertEquals(listOf(3L, 2L, 1L), p.download)
        val refreshed = Retention.plan(eps + ep(4, -1), Retention.ALL_EPISODES, true, day, now)
        assertEquals(listOf(4L, 3L, 2L, 1L), refreshed.download)
    }

    @Test fun allEpisodesDoesNotRedownloadPlayedRemovedOrExistingAudio() {
        val eps = listOf(ep(1, 100), ep(2, 20, played = true), ep(3, 3, dl = true),
            ep(4, 2).copy(autoDownloadBlocked = true))
        val p = Retention.plan(eps, Retention.ALL_EPISODES, true, day, now)
        assertEquals(listOf(1L), p.download)
    }

    @Test fun allEpisodesHasNoLatestCutoffButStillHonorsCleanupAndProtection() {
        val eps = listOf(
            ep(1, 500, dl = true),
            ep(2, 200, dl = true, played = true, playedAgo = 2),
            ep(3, 100, dl = true).copy(downloadedAt = now - 40 * day),
            ep(4, 50, dl = true, played = true, playedAgo = 5, kept = true),
            ep(5, 30, dl = true, played = true, playedAgo = 5),
        )
        val p = Retention.plan(eps, Retention.ALL_EPISODES, true, day, now,
            downloadedBeforeDays = 30, protectedIds = setOf(5L))
        assertEquals(listOf(2L, 3L), p.delete)
        assertEquals(emptyList<Long>(), p.download)
        assertEquals(emptyList<Long>(), Retention.plan(eps, Retention.ALL_EPISODES, false, day, now).delete)
    }

    @Test fun switchingFromAllToACountRestoresTheLatestCutoff() {
        val eps = (1L..5L).map { ep(it, it, dl = true) }
        assertEquals(emptyList<Long>(), Retention.plan(eps, Retention.ALL_EPISODES, true, day, now).delete)
        assertEquals(listOf(3L, 4L, 5L), Retention.plan(eps, 2, true, day, now).delete)
    }

    @Test fun equalPublicationDatesUseIdsToSelectExactlyTheRequestedCount() {
        val eps = listOf(ep(1, 1), ep(3, 1), ep(2, 1))
        assertEquals(listOf(3L, 2L), Retention.plan(eps, 2, true, day, now).download)
    }
}
