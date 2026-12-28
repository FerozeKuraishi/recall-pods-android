# U1 Green Brief: Easy Show Removal (`POD-WU-25`, `POD-ADR-010`)

Implement easy show removal across four files:
1. `app/src/main/java/app/recall/pods/policy/ShowRemoval.kt` (new file)
2. `app/src/main/java/app/recall/pods/ui/AppViewModel.kt` (small edit)
3. `app/src/main/java/app/recall/pods/MainActivity.kt` (small edit)
4. `app/src/main/java/app/recall/pods/ui/Screens.kt` (small edit)

Do NOT edit `ShowRemovalTest.kt` or any other file.

## 1. `app/src/main/java/app/recall/pods/policy/ShowRemoval.kt`
Pure Kotlin (package `app.recall.pods.policy`, NO imports from any other `app.recall.pods.*` package or Android):
- `enum class ShowMenuAction { CHOOSE_RULE, PICK_EPISODES, REMOVE_SHOW }`
- `enum class RemovalBlocker { NONE, PLAYBACK_LOADED }`
- `object ShowRemoval`:
  - `fun menuActions(): List<ShowMenuAction> = listOf(ShowMenuAction.CHOOSE_RULE, ShowMenuAction.PICK_EPISODES, ShowMenuAction.REMOVE_SHOW)`
  - `fun blocker(showEpisodeIds: Set<Long>, loadedEpisodeId: Long?): RemovalBlocker = if (loadedEpisodeId != null && loadedEpisodeId in showEpisodeIds) RemovalBlocker.PLAYBACK_LOADED else RemovalBlocker.NONE`
  - `fun blockerForShow(showId: Long, loadedShowId: Long?): RemovalBlocker = if (loadedShowId != null && loadedShowId == showId) RemovalBlocker.PLAYBACK_LOADED else RemovalBlocker.NONE`

## 2. `app/src/main/java/app/recall/pods/ui/AppViewModel.kt`
Add right next to `fun removeDownload(...)`:
```kotlin
    var loadedShowId by mutableStateOf<Long?>(null); private set

    fun syncLoadedEpisode(episodeId: Long?) {
        if (episodeId == null) {
            loadedShowId = null
            return
        }
        viewModelScope.launch {
            val found = try {
                withContext(Dispatchers.IO) { store.episode(episodeId)?.showId }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { null }
            loadedShowId = found
        }
    }
```

## 3. `app/src/main/java/app/recall/pods/MainActivity.kt`
- Inside `AppRoot(vm)`, add `LaunchedEffect(player.currentId) { vm.syncLoadedEpisode(player.currentId) }` right after the existing `LaunchedEffect(player.isPlaying, player.currentId)` block.
- Pass `player = player` to `ShowsScreen(vm, player = player, onAdd = goAdd, gridState = showsGrid) { vm.selectShow(it.id) }`.

## 4. `app/src/main/java/app/recall/pods/ui/Screens.kt`
- Add imports:
  - `import androidx.compose.material.icons.filled.MoreVert`
  - `import androidx.compose.material3.DropdownMenu`
  - `import androidx.compose.material3.DropdownMenuItem`
  - `import app.recall.pods.policy.RemovalBlocker`
  - `import app.recall.pods.policy.ShowMenuAction`
  - `import app.recall.pods.policy.ShowRemoval`
- Extract a private composable `ShowUnsubscribeDialog(show: Show, loaded: Boolean, vm: AppViewModel, player: PlayerState, onClose: () -> Unit, onRemoved: () -> Unit)` containing the existing `Stop playback first` / `ConfirmRemoval` logic from `ShowDetail`.
- Update `ShowsScreen`:
  - Add parameter `player: PlayerState? = null` (after `vm: AppViewModel`) so existing callers stay compatible.
  - Hold `var menuForShowId by rememberSaveable { mutableStateOf<Long?>(null) }`, `var ruleForShowId by rememberSaveable { mutableStateOf<Long?>(null) }`, `var confirmRemoveShowId by rememberSaveable { mutableStateOf<Long?>(null) }`.
  - Inside each `items(vm.shows, key = { it.id })` card, put a compact `IconButton` with `Icons.Default.MoreVert` (`contentDescription = "Options for ${s.title}"`) next to the episode rule label row, opening a `DropdownMenu` listing `ShowRemoval.menuActions()`:
    - `ShowMenuAction.CHOOSE_RULE` -> `"Choose download rule"` -> sets `ruleForShowId = s.id`
    - `ShowMenuAction.PICK_EPISODES` -> `"Pick episodes"` -> opens `onOpen(s)` for now (wired to the picker dialog in `POD-WU-26`)
    - `ShowMenuAction.REMOVE_SHOW` -> `"Remove show"` (in `c.danger`) -> `vm.clearRemoveError(); confirmRemoveShowId = s.id`
  - Render `EpisodeSelectionDialog` when `ruleForShowId` matches a show, and `ShowUnsubscribeDialog` when `confirmRemoveShowId` matches a show (with `loaded = player != null && ShowRemoval.blockerForShow(target.id, vm.loadedShowId) == RemovalBlocker.PLAYBACK_LOADED`).
- Update `ShowDetail`:
  - Replace `TextLink("Unsubscribe and delete downloads", { vm.clearRemoveError(); confirm = true }, color = c.danger, arrow = false)` with:
    ```kotlin
    QuietButton("Remove show", { vm.clearRemoveError(); confirm = true }, icon = Icons.Default.Delete, color = c.danger, enabled = !vm.removing)
    ```
  - Use `ShowRemoval.blocker(eps.map { it.id }.toSet(), player.currentId) == RemovalBlocker.PLAYBACK_LOADED` and `ShowUnsubscribeDialog(...)`.

Return ONLY `===FILE===` / `===EDIT===` blocks ending with `===END===`. Copy `<<<OLD` lines character for character from the provided context.
