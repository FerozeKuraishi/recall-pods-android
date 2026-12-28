# U2 Red Test Brief: EpisodePickerTest (`POD-WU-26`)

Write a JUnit 4 unit test file at `app/src/test/java/app/recall/pods/EpisodePickerTest.kt` for the pure policy helper `app.recall.pods.policy.EpisodePicker` (which does not exist yet) and for verifying retention protection of manually picked episodes via `app.recall.pods.policy.Retention`.

## Exact API to test
Package: `app.recall.pods.policy`
- `data class PickerCandidate(val id: Long, val title: String, val pubTs: Long, val downloaded: Boolean, val played: Boolean, val kept: Boolean, val autoDownloadBlocked: Boolean = false)`
- `object EpisodePicker`:
  - `fun selectableIds(episodes: List<PickerCandidate>): List<Long>` — returns IDs of episodes with `!downloaded`, sorted newest-first (`pubTs DESC`, then `id DESC`).
  - `fun selectNextMore(episodes: List<PickerCandidate>, alreadySelected: Set<Long>, count: Int): Set<Long>` — returns `alreadySelected` plus up to `count` next undownloaded, unselected episode IDs in newest-first order (`pubTs DESC`, then `id DESC`). If `count <= 0`, returns `alreadySelected`. Never adds already-downloaded IDs.
  - `fun planManualDownload(episodes: List<PickerCandidate>, requestedIds: Set<Long>): List<Long>` — returns the valid undownloaded episode IDs from `requestedIds`, sorted newest-first (`pubTs DESC`, then `id DESC`). Includes older, played, and `autoDownloadBlocked = true` episodes when explicitly requested.
  - `fun filterCandidates(items: List<PickerCandidate>, query: String): List<PickerCandidate>` — returns items whose `title` contains `query.trim()` (case-insensitive); blank query returns all `items` in original order.

## Required tests in `EpisodePickerTest`
Use `org.junit.Assert.assertEquals`, `org.junit.Assert.assertFalse`, `org.junit.Assert.assertTrue`, and `org.junit.Test` (package `app.recall.pods`).
1. `selectableIdsExcludesDownloadedAndSortsNewestFirst`: tests equal `pubTs` tie-break (`id DESC`) and excludes downloaded episodes.
2. `selectNextMorePicksNextUndownloadedUnselectedNewestFirst`: tests adding `+3 more` when one is already downloaded and one is already selected.
3. `selectNextMoreHandlesZeroNegativeAndFewerRemaining`: tests `count = 0`, `count = -2`, and `count = 5` when only 2 remain.
4. `planManualDownloadIncludesPlayedAndBlockedEpisodes`: tests an older episode with `played = true` and `autoDownloadBlocked = true` is included when requested, while downloaded and unknown IDs are excluded, sorted newest-first.
5. `filterCandidatesMatchesCaseInsensitiveTrimmedTitle`: tests blank/whitespace query returns all, trimmed mixed-case query matches substring, no match returns empty list.
6. `retentionNeverDeletesManuallyPickedOlderEpisodeOutsideLatest`: uses `EpState` and `Retention.plan(..., keepLatest = 3, autoDelete = true, graceMs = 0L, now = 100_000L, deletePlayed = true, deleteOutsideLatest = true)` to verify an older downloaded episode (#1) outside latest 3 with `kept = true` is NOT in `plan.delete`, whereas an unpinned older downloaded episode (#2) IS in `plan.delete`.

Return ONLY a single `===FILE app/src/test/java/app/recall/pods/EpisodePickerTest.kt===` block ending with `===END===`. Do not modify any other file.
