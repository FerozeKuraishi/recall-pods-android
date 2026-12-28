package app.recall.pods.policy

enum class ShowMenuAction { CHOOSE_RULE, PICK_EPISODES, REMOVE_SHOW }

enum class RemovalBlocker { NONE, PLAYBACK_LOADED }

object ShowRemoval {
    fun menuActions(): List<ShowMenuAction> = listOf(ShowMenuAction.CHOOSE_RULE, ShowMenuAction.PICK_EPISODES, ShowMenuAction.REMOVE_SHOW)

    fun blocker(showEpisodeIds: Set<Long>, loadedEpisodeId: Long?): RemovalBlocker =
        if (loadedEpisodeId != null && loadedEpisodeId in showEpisodeIds) RemovalBlocker.PLAYBACK_LOADED else RemovalBlocker.NONE

    fun blockerForShow(showId: Long, loadedShowId: Long?): RemovalBlocker =
        if (loadedShowId != null && loadedShowId == showId) RemovalBlocker.PLAYBACK_LOADED else RemovalBlocker.NONE
}
