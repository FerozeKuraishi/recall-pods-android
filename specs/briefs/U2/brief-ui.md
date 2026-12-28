# U2 Green Brief (Part B): SpecificEpisodesDialog & UI Wiring (`POD-WU-26`, `POD-ADR-011`)

Implement the separate **Pick episodes** dialog and wire it into `ShowDetail` and the `Shows` card menu (`⋮`).
Files allowed:
1. `app/src/main/java/app/recall/pods/ui/SpecificEpisodesDialog.kt` (new file)
2. `app/src/main/java/app/recall/pods/ui/AppViewModel.kt` (edit)
3. `app/src/main/java/app/recall/pods/ui/Screens.kt` (edit)

Do NOT edit `EpisodePickerTest.kt`, `ShowRemovalTest.kt`, or any other file.

## 1. `app/src/main/java/app/recall/pods/ui/SpecificEpisodesDialog.kt`
Create a spacious Compose `Dialog` (`usePlatformDefaultWidth = false`, `decorFitsSystemWindows = false`) matching `EpisodeDialog` styling (`Recall.colors`, `Serif`, `BackLink`, `Hairline`, `OutlinedTextField`, `recallFieldColors()`, `PrimaryButton`, `QuietButton`, `Tag`).
Signature:
```kotlin
@Composable
internal fun SpecificEpisodesDialog(
    showTitle: String,
    episodes: List<Episode>,
    enabled: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit,
)
```
Behavior:
- Dark/light status & nav bar icon handling matching `EpisodeDialog` (`DialogWindowProvider` + `WindowCompat.getInsetsController`).
- Convert `episodes` to `List<PickerCandidate>` via `remember(episodes)`.
- State:
  - `var query by rememberSaveable { mutableStateOf("") }`
  - `var selected by rememberSaveable { mutableStateOf(listOf<Long>()) }` (use `List<Long>` so `rememberSaveable` works cleanly without a custom Saver, converting to `selected.toSet()` when calling `EpisodePicker` or `onConfirm`).
- Header: `BackLink("Cancel", onDismiss)` + `Hairline()`, then `Text("Pick episodes", fontFamily = Serif, fontSize = 26.sp, color = c.text)` and `Text(showTitle, fontSize = 13.sp, color = c.accent, fontWeight = FontWeight.SemiBold)`.
- Filter box: `OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search episodes") }, singleLine = true, colors = recallFieldColors(), modifier = Modifier.fillMaxWidth())`.
- Quick-pick row (`FlowRow` with `spacedBy(8.dp)`):
  - `QuietButton("+3 more", { selected = EpisodePicker.selectNextMore(candidates, selected.toSet(), 3).toList() }, enabled = enabled)`
  - `QuietButton("+5 more", { selected = EpisodePicker.selectNextMore(candidates, selected.toSet(), 5).toList() }, enabled = enabled)`
  - If `selected.isNotEmpty()`: `TextButton(onClick = { selected = emptyList() }, enabled = enabled) { Text("Clear", color = c.muted) }`
- Scrollable `LazyColumn(Modifier.weight(1f).fillMaxWidth())` showing `EpisodePicker.filterCandidates(candidates, query)`:
  - For each candidate (keyed by `it.id`):
    - `Row` with `Checkbox` (`checked = it.id in selectedSet || it.downloaded`, `enabled = enabled && !it.downloaded`, `onCheckedChange = { checked -> ... }`, `colors = CheckboxDefaults.colors(checkedColor = c.accent)`).
    - Column showing title (`maxLines = 2, overflow = TextOverflow.Ellipsis`), plus a compact `FlowRow` with `Tag("On phone", strong = true)` if `downloaded`, `Tag("Played")` if `played`, `Tag("Protected")` if `kept`.
    - `Hairline()`.
- Footer disclosure + confirm button:
  - Muted 12.sp note: `"Picked episodes stay protected from automatic cleanup until you unprotect or remove them. Downloads follow your network setting."`
  - `PrimaryButton(text = if (selected.isEmpty()) "Select episodes" else "Download ${selected.size} episode${if (selected.size == 1) "" else "s"}", enabled = enabled && selected.isNotEmpty(), onClick = { onConfirm(selected.toSet()) }, modifier = Modifier.fillMaxWidth())`.
- Empty filter result message when filtered list is empty: `"No episodes match \"$query\"."`.
- Keep all imports clean and standard (no unused or invented APIs).

## 2. `app/src/main/java/app/recall/pods/ui/AppViewModel.kt`
Add right after `fun setEpisodeSelection(...)`:
```kotlin
    fun loadEpisodesForPicker(showId: Long, onLoaded: (List<Episode>) -> Unit) {
        viewModelScope.launch {
            val eps = try {
                withContext(Dispatchers.IO) { store.episodes(showId) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                AppLogs.record("Picker", "picker_load_failed", e)
                emptyList()
            }
            onLoaded(eps)
        }
    }

    fun downloadSpecificEpisodes(show: Show, episodeIds: Set<Long>) = launchIO {
        if (episodeIds.isEmpty()) return@launchIO
        busy = "Downloading episodes for ${show.title}…"
        try {
            val result = Sync.downloadEpisodes(app, show.id, episodeIds) { done, total ->
                busy = if (done < total) "Downloading ${show.title}: ${done + 1} of $total..." else "Finishing ${show.title}..."
            }
            val skipped = result?.skippedWifiOnly ?: 0
            val wifiNote = DownloadPolicy.waitingNote(skipped, result?.waitingFor).let { if (it.isEmpty()) "" else " $it" }
            if (result?.error != null) {
                postNotice("Some picked downloads could not finish: ${result.error}.$wifiNote", isError = true)
            } else {
                postInfo("${count(result?.downloaded ?: 0, "picked episode")} downloaded and protected.$wifiNote")
            }
        } finally { busy = null }
    }
```

## 3. `app/src/main/java/app/recall/pods/ui/Screens.kt`
- In `ShowsScreen`:
  - Add `var pickingForShowId by rememberSaveable { mutableStateOf<Long?>(null) }` and `var pickerEpisodes by remember { mutableStateOf<List<Episode>>(emptyList()) }`.
  - When `ShowMenuAction.PICK_EPISODES` is tapped:
    `menuForShowId = null; pickingForShowId = s.id; pickerEpisodes = emptyList(); vm.loadEpisodesForPicker(s.id) { if (pickingForShowId == s.id) pickerEpisodes = it }`
  - Render `SpecificEpisodesDialog` when `vm.shows.firstOrNull { it.id == pickingForShowId }` is non-null, confirming via `vm.downloadSpecificEpisodes(target, ids)`.
- In `ShowDetail`:
  - Add `var pickingEpisodes by rememberSaveable(show.id) { mutableStateOf(false) }`.
  - Replace the single `TextButton("Choose episodes")` with a `FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp))` containing:
    - `TextButton(onClick = { choosingEpisodes = true }, enabled = vm.busy == null) { Text("Choose episodes", color = c.accent) }`
    - `QuietButton("Pick episodes", { pickingEpisodes = true }, enabled = vm.busy == null)`
  - Render `SpecificEpisodesDialog(showTitle = show.title, episodes = eps, enabled = vm.busy == null, onDismiss = { pickingEpisodes = false }, onConfirm = { ids -> pickingEpisodes = false; vm.downloadSpecificEpisodes(show, ids) })` when `pickingEpisodes` is true.

Return ONLY `===FILE===` / `===EDIT===` blocks ending with `===END===`. Copy `<<<OLD` lines character for character from the provided context.
