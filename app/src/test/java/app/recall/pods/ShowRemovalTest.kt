package app.recall.pods

import app.recall.pods.policy.RemovalBlocker
import app.recall.pods.policy.ShowMenuAction
import app.recall.pods.policy.ShowRemoval
import org.junit.Assert.assertEquals
import org.junit.Test

class ShowRemovalTest {

    @Test
    fun menuActionsListsRulePickerAndRemoveInOrder() {
        assertEquals(
            listOf(ShowMenuAction.CHOOSE_RULE, ShowMenuAction.PICK_EPISODES, ShowMenuAction.REMOVE_SHOW),
            ShowRemoval.menuActions()
        )
    }

    @Test
    fun blockerBlocksWhenLoadedEpisodeBelongsToShow() {
        val showEpisodeIds = setOf(10L, 11L, 12L)
        assertEquals(
            RemovalBlocker.PLAYBACK_LOADED,
            ShowRemoval.blocker(showEpisodeIds, 11L)
        )
    }

    @Test
    fun blockerAllowsWhenLoadedEpisodeIsNullOrOtherShow() {
        val showEpisodeIds = setOf(10L, 11L, 12L)
        assertEquals(
            RemovalBlocker.NONE,
            ShowRemoval.blocker(showEpisodeIds, null)
        )
        assertEquals(
            RemovalBlocker.NONE,
            ShowRemoval.blocker(showEpisodeIds, 99L)
        )
    }

    @Test
    fun blockerAllowsEmptyShow() {
        assertEquals(
            RemovalBlocker.NONE,
            ShowRemoval.blocker(emptySet(), 10L)
        )
    }

    @Test
    fun blockerForShowMatchesLoadedShowOnly() {
        assertEquals(
            RemovalBlocker.PLAYBACK_LOADED,
            ShowRemoval.blockerForShow(3L, 3L)
        )
        assertEquals(
            RemovalBlocker.NONE,
            ShowRemoval.blockerForShow(3L, 4L)
        )
        assertEquals(
            RemovalBlocker.NONE,
            ShowRemoval.blockerForShow(3L, null)
        )
    }
}
