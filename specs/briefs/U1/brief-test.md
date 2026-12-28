# U1 Red Test Brief: ShowRemovalTest (`POD-WU-25`)

Write a JUnit 4 unit test file at `app/src/test/java/app/recall/pods/ShowRemovalTest.kt` for the pure policy helper `app.recall.pods.policy.ShowRemoval` (which does not exist yet).

## Exact API to test
Package: `app.recall.pods.policy`
- `enum class ShowMenuAction { CHOOSE_RULE, PICK_EPISODES, REMOVE_SHOW }`
- `enum class RemovalBlocker { NONE, PLAYBACK_LOADED }`
- `object ShowRemoval`:
  - `fun menuActions(): List<ShowMenuAction>` — returns `listOf(ShowMenuAction.CHOOSE_RULE, ShowMenuAction.PICK_EPISODES, ShowMenuAction.REMOVE_SHOW)`
  - `fun blocker(showEpisodeIds: Set<Long>, loadedEpisodeId: Long?): RemovalBlocker` — returns `RemovalBlocker.PLAYBACK_LOADED` when `loadedEpisodeId != null && loadedEpisodeId in showEpisodeIds`, otherwise `RemovalBlocker.NONE`
  - `fun blockerForShow(showId: Long, loadedShowId: Long?): RemovalBlocker` — returns `RemovalBlocker.PLAYBACK_LOADED` when `loadedShowId != null && loadedShowId == showId`, otherwise `RemovalBlocker.NONE`

## Required tests in `ShowRemovalTest`
Use `org.junit.Assert.assertEquals` and `org.junit.Test` (package `app.recall.pods`).
1. `menuActionsListsRulePickerAndRemoveInOrder`: asserts `ShowRemoval.menuActions()` equals `listOf(ShowMenuAction.CHOOSE_RULE, ShowMenuAction.PICK_EPISODES, ShowMenuAction.REMOVE_SHOW)`.
2. `blockerBlocksWhenLoadedEpisodeBelongsToShow`: tests `showEpisodeIds = setOf(10L, 11L, 12L)` and `loadedEpisodeId = 11L` returns `RemovalBlocker.PLAYBACK_LOADED`.
3. `blockerAllowsWhenLoadedEpisodeIsNullOrOtherShow`: tests `loadedEpisodeId = null` and `loadedEpisodeId = 99L` both return `RemovalBlocker.NONE`.
4. `blockerAllowsEmptyShow`: tests `showEpisodeIds = emptySet()` and `loadedEpisodeId = 10L` returns `RemovalBlocker.NONE`.
5. `blockerForShowMatchesLoadedShowOnly`: tests `(showId = 3L, loadedShowId = 3L)` returns `PLAYBACK_LOADED`, while `(3L, 4L)` and `(3L, null)` return `NONE`.

Return ONLY a single `===FILE app/src/test/java/app/recall/pods/ShowRemovalTest.kt===` block ending with `===END===`. Do not modify any other file.
