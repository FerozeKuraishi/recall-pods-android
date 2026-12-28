# U2 Green Brief (Part A): EpisodePicker Policy & Sync.downloadEpisodes (`POD-WU-26`, `POD-ADR-011`)

Implement the pure manual episode picker policy and the locked batch download helper in `Sync.kt`.
Files allowed:
1. `app/src/main/java/app/recall/pods/policy/EpisodePicker.kt` (new file)
2. `app/src/main/java/app/recall/pods/data/Sync.kt` (edit)

Do NOT edit `EpisodePickerTest.kt` or any other file.

## 1. `app/src/main/java/app/recall/pods/policy/EpisodePicker.kt`
Pure Kotlin (package `app.recall.pods.policy`, NO imports from Android or any other `app.recall.pods.*` package):
- `data class PickerCandidate(val id: Long, val title: String, val pubTs: Long, val downloaded: Boolean, val played: Boolean, val kept: Boolean, val autoDownloadBlocked: Boolean = false)`
- `object EpisodePicker`:
  - `fun selectableIds(episodes: List<PickerCandidate>): List<Long>` — IDs of episodes with `!it.downloaded`, sorted newest-first (`compareByDescending<PickerCandidate> { it.pubTs }.thenByDescending { it.id }`).
  - `fun selectNextMore(episodes: List<PickerCandidate>, alreadySelected: Set<Long>, count: Int): Set<Long>`:
    - If `count <= 0`, return `alreadySelected`.
    - Find up to `count` IDs from `selectableIds(episodes)` that are NOT in `alreadySelected`, and return `alreadySelected + extras`.
  - `fun planManualDownload(episodes: List<PickerCandidate>, requestedIds: Set<Long>): List<Long>` — returns IDs in `selectableIds(episodes)` that are also in `requestedIds` (newest-first, includes played and `autoDownloadBlocked = true` episodes when requested, excludes downloaded and unknown IDs).
  - `fun filterCandidates(items: List<PickerCandidate>, query: String): List<PickerCandidate>`:
    - `val q = query.trim()`
    - If `q.isEmpty()`, return `items`.
    - Otherwise return `items.filter { it.title.contains(q, ignoreCase = true) }`.

## 2. `app/src/main/java/app/recall/pods/data/Sync.kt`
Add imports for `app.recall.pods.policy.EpisodePicker` and `app.recall.pods.policy.PickerCandidate`.
Add a new method on `object Sync` (right after `suspend fun download(...)`):
```kotlin
    /** Download explicitly picked episodes under the lock, check DownloadGate, index text, and protect finished picks. */
    suspend fun downloadEpisodes(
        context: Context, showId: Long, episodeIds: Set<Long>,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): SyncResult? = lock.withLock {
        val store = Store.get(context)
        val show = store.show(showId) ?: return@withLock null
        val candidates = store.episodes(showId).map {
            PickerCandidate(it.id, it.title, it.pubTs, it.downloaded, it.played, it.kept, it.autoDownloadBlocked)
        }
        val toDownload = EpisodePicker.planManualDownload(candidates, episodeIds)
        var downloaded = 0; var skippedWifiOnly = 0; var failed = 0
        var firstError: String? = null
        var waitingFor: NetworkDecision? = null
        val coroutineContext = currentCoroutineContext()
        var networkAllowed = DownloadPolicy.canDownloadNow(context)
        val gate = DownloadGate.forContext(context)
        onProgress(0, toDownload.size)
        for ((index, id) in toDownload.withIndex()) {
            coroutineContext.ensureActive()
            val ep = store.episode(id) ?: continue
            try {
                downloadEpisode(context, store, ep, gate) { _, _ ->
                    coroutineContext.ensureActive()
                    gate.check()
                }
                store.setKept(ep.id, true)
                downloaded++
                store.episode(ep.id)?.let { indexText(store, it, networkAllowed) }
            } catch (e: CancellationException) { throw e }
            catch (e: WifiOnlyBlocked) {
                skippedWifiOnly = toDownload.size - index
                networkAllowed = false
                waitingFor = e.reason
                onProgress(index, toDownload.size)
                break
            }
            catch (e: Exception) {
                failed++
                AppLogs.record("Sync", "episode_download_failed", e, ErrorText.statusOf(e))
                if (firstError == null) firstError = ErrorText.describe(e)
            }
            onProgress(index + 1, toDownload.size)
        }
        SyncResult(
            show.title, 0, downloaded, 0,
            if (failed == 0) null else "$failed episode download(s) failed: $firstError",
            skippedWifiOnly,
            waitingFor = waitingFor,
        )
    }
```

Return ONLY `===FILE===` / `===EDIT===` blocks ending with `===END===`. Copy `<<<OLD` lines character for character from the provided context.
