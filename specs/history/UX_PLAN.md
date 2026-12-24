# Recall Pods UX plan

**Start with the first listen.** On a 360 × 640 dp screen with three downloads, Latest showed a headline, two buttons and three counts. All three Play buttons were below the fold. Give that space to the first episode. Keep the warm background, green actions, serif titles and illustrated initials.

This is an implementation queue for local coding models. The Android UI is unchanged. The baseline is the **five-tab working tree** reviewed on 2026-12-20. It includes local changes beyond `237e881`, including `Theme.kt`, `Components.kt`, `AiModelsDialog.kt`, `MemorySaverScreen.kt` and the debug application ID. Committing this plan does not publish those changes. Use the working tree containing them or a revision that includes them. On the older four-tab checkout, UX01 still applies to `MiniPlayer`. Recheck each other task's symbols before editing. Never recreate a missing feature just to carry out a UI ticket.

## What the review found

These are emulator captures from a temporary API 36 debug install with synthetic episodes. Each link opens the original screenshot. The suggested targets are acceptance criteria for future work.

| Evidence | User impact | Target |
| --- | --- | --- |
| [Latest with three downloads](../../docs/ux/baseline/latest.png) | Check now gets the strongest emphasis even when audio is ready. | A first-time listener can find a show immediately. A returning listener can play the newest episode without scrolling. |
| [Large text and mini-player](../../docs/ux/baseline/large-text.png) | At 150% text, Add a show clips. The player shows “The nig…” and drops the time. Its 10 icon actually skips back 15 seconds. | Reflow actions, preserve elapsed time and match the skip labels to playback. |
| [Compact Shows in dark mode](../../docs/ux/baseline/compact-shows.png) | At 320 dp and 150%, the cover captions collide with the initials. Storage wraps onto a second line with a single letter. | Remove decorative text when space is tight and align all five destinations. |
| [Ask after completion](../../docs/ux/baseline/ask-submitted.png) and [after scrolling](../../docs/ux/baseline/ask-result.png) | The question and suggestions look unchanged. The result exists below them. The server session is labeled “On device”. | Show the destination before submission and bring the answer into view once. |
| [Models on a low-memory emulator](../../docs/ux/baseline/models.png) | A provider labeled Unsupported offers Use. A missing 2.6 GB model is tagged Active. | Separate selected, installed, configured and ready states. |
| [Storage at 150%](../../docs/ux/baseline/storage.png) | Three narrow columns break words. Review cleanup follows every rule and every show. | Put the estimated savings and review action first, then show the rules. |

I also reproduced two navigation issues. System Back from a show opened the launcher. After declining notifications, changing font scale triggered the permission prompt again. The search error and removal risks below come from reading the source.

## How to dispatch work

Run `node scripts/ux-task.cjs` to list the queue. Run `node scripts/ux-task.cjs UX01` to print one self-contained assignment. Give the output to a coding model with repository access. The helper only prints text. For chat-only models, include the named functions, their imports and any referenced data classes, then request a unified diff. The same instructions and cards are readable below without Node.

| Order | Work | Why this order |
| --- | --- | --- |
| P0 · UX01–UX05 | Skip controls, Back, Latest, permissions, provider disclosure | Resolve misleading controls and interruptions in the shortest paths. |
| P1 · UX06–UX11 | Adaptive actions, compact navigation, player, Add, Ask, model setup | Make the common flows work with larger text, slow requests and different AI providers. |
| P2 · UX12–UX14 | Episode choice, removal and Storage | Make the storage consequences clear before a listener commits. |

Run in numerical order by default. “After” lists hard dependencies if you reorder. S is a localized edit. M touches state or multiple components. Work sequentially on shared files, especially `ui/Screens.kt` and `ui/AppViewModel.kt`. For a short first pass, finish UX01–UX03 and replay the first-listen flow before continuing. Use one context window per ticket.

## Shared assignment

Implement only the requested ticket in Recall Pods, an Android Jetpack Compose and Material 3 app. Paths in tickets are relative to `app/src/main/java/app/recall/pods/`. Start with `git status --short` and read the named functions plus their callers. Check prerequisites against the actual code. If a required symbol is missing, identify the mismatch and limit changes to the applicable scope.

- Preserve existing edits, playback and download behavior, the five destinations where present, dark mode and Recall styling. Reuse existing components. Avoid unrelated rewrites, new dependencies, migrations, model downloads and network services.
- Prefer one primary action per state. Use 16–20 dp page gutters, readable theme text, 48 dp touch targets and wrapping actions. Keep full accessible names. Avoid shrinking text to fit. Keep I/O out of composition.
- For changed pure logic, add focused JUnit 4 cases in `app/src/test/java/app/recall/pods/`. From the repo root with JDK 17 and SDK 37, run `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain` and `git diff --check`. Check the actual diff, including new files.
- Exercise the ticket's checks on a disposable debug emulator using “Local verification” in `UX_PLAN.md`. Use 360 × 640 dp at 100% and 320 × 640 dp at 150%, including dark mode. Record any checks you could not run. Never substitute unit test success for a visual check.
- Return the ticket ID, changes, checks with results, remaining risks and next eligible ticket. If asked to commit, isolate only your hunks. When a target file already has uncommitted work that cannot be separated, leave a scoped diff and name the conflict. Never stage the whole tree.

## Tickets

### UX01 · P0 · S · Make rewind mean 15 seconds

**After** — none. **Edit** `ui/Screens.kt`, `MiniPlayer` and the current-item controls in `EpisodeDialog` where present. Read `ui/Player.kt` and `play/PlaybackService.kt`.

1. Replace the two `Replay10` glyphs with one shared, legible 15-second back control. A compact “−15” text button with a single “Back 15 seconds” accessibility label works with the existing icon set. Pair it with “+30” or the matching forward glyph.
2. Keep `seekBy(-15_000)` and `seekBy(30_000)`. Use a 48 dp hit area. Disable relative seek while duration is unknown because `seekBy` currently clamps an unknown duration to zero. Leave Play/Pause available.

**Pass** — On the 90-second fixture, pause at 0:40, rewind to 0:25, then advance to 0:55. Check both surfaces, start/end clamping and TalkBack. No control shows 10. Keep the service intervals intact.

### UX02 · P0 · S · Make system Back follow the visible hierarchy

**After** — none. **Edit** `MainActivity.kt`, `AppRoot`. Read `ShowDetail` and `AppViewModel.selectShow`.

1. Route system Back and “All shows” through the same close-show callback. Use the existing activity Compose `BackHandler` only for a selected show on Shows. Let open dialogs handle dismissal first. Root behavior remains Android's default.
2. Preserve the Shows grid scroll position across opening and closing a show, for example by hoisting its lazy grid state. If needed, pass it to `ShowsScreen` in `ui/Screens.kt`. Keep the current player alive.

**Pass** — Open Shows → River Journal → episode → model dialog. Repeated Back closes models, episode, show in that order. Test the episode-choice and unsubscribe dialogs too. Dismissal never confirms. Back at the grid can leave the app. Compare the toolbar path.

### UX03 · P0 · M · Put a playable episode at the top of Latest

**After** — none. **Edit** `ui/Screens.kt`, `LatestScreen`, and `ui/AppViewModel.kt`, `reload`. Read `data/Store.kt`, `inbox`. Keep `onAdd` and the existing keyed `EpisodeRow` list.

1. Distinguish the first in-flight library read from a loaded empty library. Show a brief loading state until the first result, then retain the last successful list during refresh. On initial failure show Retry. A cancelled older read must not replace a newer one.
2. With no shows, use one compact welcome headed “Find your first podcast”, a short line explaining automatic downloads and a primary “Find a podcast” opening Add. Remove zero stats, redundant empty panels and Check now in this state.
3. With shows, replace the hero and stat strip with a short serif “Latest”, secondary Check now and a single count line. Put rows immediately below. A subscribed library with an empty inbox gets “No episodes here yet” with Check now and an Add shortcut. During sync show progress once. Keep the Add tab accessible in every state.

```text
Latest                         Check now
3 on phone · 1 show
[art] River Journal             Keep   Play
      The night the river rose …
      On phone · 1 min
```

**Pass** — Cold start, empty, loading, subscribed-empty and three downloads are visually distinct. At 360 × 640 dp and default font the first full row and Play fit without a swipe, including with the mini-player visible. With larger text the page can scroll. “On phone” counts only `downloaded` rows, since `inbox` includes streams. Newest-first ordering stays unchanged.

### UX04 · P0 · S · Ask for notifications in context

**After** — none. **Edit** `MainActivity.kt`, `AppRoot`, and `ui/AiModelsDialog.kt`. Read `work/ModelDownloadWorker.kt`.

1. Remove the unconditional `LaunchedEffect(Unit)` permission launch. In model setup offer an explicit “Show download notifications” action with a brief explanation of background model progress. Use the existing permission launcher, check API 33+ and the grant state, and request only on that action.
2. Grant, dismissal and denial must all leave the normal download action usable. Keep the worker's foreground notification code. Do not imply that following a show enables new-episode alerts.

**Pass** — Fresh API 36 install without a pre-grant opens straight to Latest. Decline from setup, rotate, change text size, reopen and play audio without another prompt. Granted and pre-33 states have no redundant action. Use a fresh test emulator because `run-local.ps1` pre-grants the permission.

### UX05 · P0 · M · Say where questions and excerpts go

**After** — none. **Edit** `ui/Screens.kt`, `AskScreen`, `ModelCard`, `EpisodeDialog` and `AddScreen`. Read `ai/Features.kt` and `ai/LocalHttpBackend.kt`. A small pure helper in `ui/AiCopy.kt` is fine.

1. Derive the location label from `vm.activeModel.runtime`. For LiteRT and system AI use “On this device”. For `LOCAL_HTTP` use “Configured server” plus a safely parsed host and port only. Loopback can forward to another computer. Never display credentials, path, query, token or raw invalid URL.
2. Before Ask, disclose “Your question and matching excerpts go to the configured server.” For Summarize explain that episode text is sent. Update button, busy and ready copy together. HTTP `Ready` means settings exist, so say “Configured” until a successful check. Remove unconditional on-phone claims.
3. In Add distinguish opening a feed link from directory search. Explain that an available AI provider may rewrite a failed search and the revised terms go to the directory. Keep the search usable without AI.

**Pass** — Test all three runtimes including a forwarded localhost, a LAN URL and a malformed URL. Unit-test the display helper with fake user info, path and query. No secrets appear. Switching providers updates all relevant surfaces. Recheck the fixture with HTTP selected.

### UX06 · P1 · M · Let actions grow with text

**After** — none. **Edit** `ui/Components.kt`, `PrimaryButton` and `QuietButton`, plus `TextLink` and paired action rows in `ui/Screens.kt`. Use the same pattern for paired controls in `ui/AiModelsDialog.kt`.

1. Replace fixed 44 dp heights with a minimum of 48 dp and content padding that lets labels wrap vertically. Keep icons decorative alongside labels. Give text links and custom play circles full hit targets with separate button semantics.
2. Use a wrapping `FlowRow` or stacked full-width actions where adjacent buttons would squeeze. Start with Play/Download, Keep/Mark played, Download/Models and Import/Refresh. Keep the primary action first in reading order.

**Pass** — Check 100%, 150% and 200% text. All button labels are visible and tappable, including when a model name or episode title wraps. Tapping Keep or Play never opens the parent row. Verify disabled states and keyboard focus. Compare [the clipped example](../../docs/ux/baseline/large-text.png).

### UX07 · P1 · M · Keep navigation and cover art readable

**After** — UX02. **Edit** `MainActivity.kt`, `NavigationBarItem` labels, `ui/Components.kt`, `ShowArtBox`, and `ShowsScreen` in `ui/Screens.kt`.

1. Preserve all five destinations. Use single-line labels when they fit. At compact width with large text, show a visible label for the selected destination and accessible names for every icon. If the selected label cannot fit, put the full destination name in the page heading. Prevent duplicate icon and label announcements.
2. Remove the two decorative slogans from tight fallback covers. Keep the tinted rings and initials, fit them within the tile and exclude decorative lettering from accessibility. Use an adaptive grid with a minimum readable tile width, falling back to one column when needed.

**Pass** — Repeat [compact dark Shows](../../docs/ux/baseline/compact-shows.png) with no image and a long name. No overlapping letters, split Storage label or misaligned targets. Check all five selected states, then a wider portrait or landscape screen with working artwork.

### UX08 · P1 · M · Keep the current episode identifiable

**After** — UX01, UX06. **Edit** `ui/Screens.kt`, `MiniPlayer`, `EpisodeRow` and `EpisodeDialog`. Read `ui/Player.kt`.

1. In the compact player keep cover, title, elapsed time, Play/Pause and progress. Move output and skips to the full player when space is tight. Keep all controls on wider layouts. Reserve a separate elapsed-time slot instead of appending it to an ellipsized subtitle. Make the title area open details with an accessible “Open player” action.
2. In detail, use `isCurrent` for Play/Pause and positive duration for the slider. Keep the same item loaded during buffering. Put the clock below controls when necessary. Preview the slider position locally during drag and seek once on release, preserving accessibility adjustment.
3. For unfinished episodes, show a short “Resume at 0:25” cue using live position for the current ID and saved `positionMs` otherwise. Ignore zero, completed and out-of-range positions. Keep “Streams” and “On phone” distinct.

**Pass** — Play the long fixture title, pause, change tabs, open the mini-player, scrub and resume. Title and elapsed time survive compact width. The slider never fights polling or seeks to zero while duration is unknown. A timed citation still overrides saved position. Unit-test the resume label boundaries.

### UX09 · P1 · M · Make Add results and retries obvious

**After** — UX05. **Edit** `ui/Screens.kt`, `AddScreen` and `CandidateRow`, `ui/AppViewModel.kt`, `search`, and `ai/Features.kt`, `Discover`. Preserve name, URL, Apple lookup and optional rewrite paths.

1. Replace the tall introduction with “Find a podcast” and a short “Name or feed link” field label. Route keyboard Search and the button through one trimmed, nonblank, single-flight action. Clear focus and dismiss the keyboard after submission. Account for keyboard insets so the field and results stay reachable.
2. Keep the submitted query with its results in the view model. Retain the draft across tab changes. Present loading, successful empty, results and retryable error separately. `Discover` currently swallows failures with `runCatching`. Preserve successful fallbacks, propagate cancellation and surface a final transport failure as a safe error instead of “No open feed found”.
3. Reveal the first result on completion. Keep the Follow → episode choice flow. When followed, show a distinct Following state with an “Open show” action. Wire the callback through `MainActivity.kt` using the matching feed URL and `vm.selectShow`.

**Pass** — The fixture URL yields one visible result after either submit action. Double submit starts one request. `/fail` offers Retry, a successful empty lookup shows alternate search advice and the draft survives switching tabs. Cover blank, empty, fallback success and transport error with fakes or a pure result mapper. Never send test queries to a live directory.

### UX10 · P1 · M · Bring the answer and its evidence into view

**After** — UX05. **Edit** `ui/Screens.kt`, `AskScreen` and `AnswerCard`, and `ui/AppViewModel.kt`, `ask`. Read `ai/Features.kt`, `Ask.askStream` and `Source`.

1. Put the model status and question field above suggestions. When setup is needed show one clear setup action. When ready, explain “Searches available transcripts and show notes”. Keep a submitted question with its answer independently of the editable draft.
2. On submit dismiss the keyboard and show a keyed answer item directly after the question. Scroll to it once per submitted request, including repeated identical questions. Hide suggestions during results. Preserve scroll while cumulative updates stream. Keep the initial sources-only emission, render explicit no-match and error states, and offer Retry. Never leave “Writing answer…” after failure.
3. Label sources via `episode.textSource`. Show the full short excerpt, adding an ellipsis only when truncated. Offer “Play from 0:12” for a genuine positive transcript time and “Play episode” for untimed notes. Preserve `player.play(..., startPositionMs = ...)`. Keep the accuracy reminder.

**Pass** — With the mock provider, ask `rainfall` and see progress or the answer without a swipe. Check the 0:12 transcript jump, `canopy` without a timestamp, `zeppelin` with no matches and a disconnected server with Retry. Scroll while streaming and verify no snap-back. Changing a draft cannot relabel the last answer.

### UX11 · P1 · M · Match model actions to provider state

**After** — UX05, UX06. **Edit** `ui/AiModelsDialog.kt`, `ModelCatalogRow` and `ui/Screens.kt`, `ModelCard`. Use an independent pure `ui/ModelActions.kt` helper with tests. Read `ai/DeviceProfiler.kt`, `ai/LlmBackend.kt` and `ui/AppViewModel.kt`.

1. Keep the current selection and its next action at the top. Use “Selected” for user choice and “Ready” only when status warrants it. Compatibility, installation and selection are different. Put server setup within easy reach and place hardware and token fields under Advanced. Mask secret fields. Trigger server discovery on explicit Fetch, clearing stale results when the endpoint changes.
2. Share one decision table between Ask and the catalog. Apply the first relevant rules below. Keep alternatives reachable, respect disk checks and preserve the existing backend selection and download APIs.

| Condition | UI |
| --- | --- |
| Running file download | Match `downloadingModelId` before displaying progress or Pause. Prevent a second download from silently replacing it. |
| System AI downloading | Show indeterminate progress. The file worker's Pause cannot stop system downloads. |
| Unsupported | Explain the reason and offer another provider. Hide Use and Download for that entry. |
| Tight on RAM | Show a warning before an explicit choice. Never mark as recommended. |
| Missing file | Download with size if a URL exists. Otherwise open the existing file picker via Import. |
| HTTP | Offer Configure, then Fetch and Save. Keep the distinction between configured and reachable. |
| Compatible system AI or installed file | Use the actual status for setup or selection. Confirm deletion of an installed file by name and size. |

**Pass** — Table-test each row including switching away mid-download, system vs file progress and import-only files. On a low-RAM emulator compare [Models](../../docs/ux/baseline/models.png). Unsupported has no Use, and an absent selected file is never called ready. A dialog opened just to browse makes no server probe. Use simulated download states.

### UX12 · P2 · S · Explain the download choice before following

**After** — none. **Edit** `ui/EpisodeSelectionDialog.kt`. Read `CandidateRow`, `ShowDetail` and `policy/Retention.kt`.

1. Label radio options “Latest episodes” and “All available episodes”. Place the numeric field immediately below its selected option. Keep the default of 3 and remember the draft while toggling. Replace the “more than 10” hint with a short preview such as “Up to 3 newest episodes now, plus future releases.”
2. For All, explain that the archive can use significant data and storage. Keep the played/removed skip and Memory Saver caveats. State that downloads begin on confirmation. Avoid a Wi-Fi-only promise for manual actions or an invented size estimate.

**Pass** — Validate blank, zero, negative, overflow, 1, 11 and All. Confirm emits the chosen positive integer or `Retention.ALL_EPISODES` once. Cancel changes nothing. Check both Follow and Choose episodes with the keyboard visible.

### UX13 · P2 · M · Separate removing audio from unfollowing a show

**After** — UX02, UX06. **Edit** `ui/Screens.kt`, `EpisodeDialog` and `ShowDetail`, plus the corresponding `ui/AppViewModel.kt` actions. Read `data/Store.kt`, `deleteFile` and `unsubscribe`, and `play/PlaybackFiles.kt`.

1. Replace “Keep forever” with “Protect from cleanup”. For manual removal show “Remove download?” with the title, a Cancel action and text explaining that episode history and indexed text remain. Automatic re-download is blocked until manual download. Explain that protection covers automatic cleanup.
2. The unsubscribe confirmation must explain that downloads including kept items, episodes, summaries and indexed text for the show are removed on success. Block the action for a show containing the currently loaded item, even paused. The store deletes files in a loop and can partly succeed. Keep the store's own protection checks.
3. Disable duplicate confirms while pending. Return to the grid only on success. On failure reload the actual state and show an inline error on the current surface. A root snackbar can be obscured by a dialog. Never promise Undo or atomic deletion.

**Pass** — Cancel both actions, test a kept episode, a paused episode, an injected failure and a successful removal using only disposable fixture data. Manual removal preserves search results. Unsubscribing removes the show. Verify no changes to deletion policy or database schema.

### UX14 · P2 · M · Show cleanup savings before settings

**After** — UX06. **Edit** `ui/MemorySaverScreen.kt`, `MemorySaverScreen` and `CleanupToggle`. Read `data/MemorySaver.kt`, `StorageSnapshot` and `clean`.

1. Use a compact “Storage” heading. Move the existing reclaimable size, file count and Review cleanup above per-show settings. Keep loading, unavailable with Refresh, zero matches and in-progress states distinct. Say “Up to” for estimates.
2. Replace the cramped stats on narrow or large-text layouts with labeled rows for Audio, Unfinished downloads and Models. Keep individual values readable. Preserve automatic cleanup, its paused explanation, per-show exclusions and the debug-only boundary.
3. Let listeners uncheck files in the review dialog. Start with the captured preview, identify selections by path, recompute count and bytes and disable Remove when none remain. Submit only selected **original** `CleanupFile` objects via `vm.cleanStorage`. Never expand a stale preview to new files. Preserve eligibility rechecks and show actual freed bytes.

**Pass** — On the fixture pause Automatic cleanup, then reduce Latest 3 to Latest 1 with outside-latest cleanup enabled. Two older downloaded files should qualify if unprotected. Deselect one, confirm and verify exactly one disappears. Kept, excluded and loaded items stay protected. Check Cancel, zero matches, changing eligibility and [large text](../../docs/ux/baseline/storage.png). Test subset totals in JUnit.

## Local verification

### Build

Run from the root in PowerShell. Use the installed JDK 17 and Android SDK platform 37 paths on other hosts. The reviewed workspace passed the offline build using cached artifacts. Six JUnit suites reported 35 tests with no failures or skips. The current Gradle setup has no Compose instrumentation suite.

```powershell
$env:ANDROID_HOME = 'E:\android-sdk'
$env:JAVA_HOME = 'E:\android-sdk\jdk\jdk-17.0.20.1+1'
.\gradlew.bat --offline :app:testDebugUnitTest :app:assembleDebug --console=plain
git diff --check
```

Omit `--offline` when dependency downloads are needed and available. Check for an existing SDK path in `local.properties`. Keep environment paths out of source control.

### Reproduce without a podcast account or AI weights

1. Start a disposable API 36 emulator. For first-launch checks use a fresh debug install, without `scripts/run-local.ps1`. That local script can target a physical phone automatically and grants notifications.
2. In a separate terminal run `node scripts/ux-fixture.cjs`. This loopback-only Node server provides a synthetic RSS feed, silent 90-second WAV tracks, one timed transcript, a deliberate HTTP 503 and a fixed two-part model response. It discards request bodies. It tests UI behavior, not AI quality.
3. In PowerShell select the **test emulator** from `adb devices`. Replace the example serial with that emulator. Use an unused reverse port mapping.

```powershell
$adb = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
& $adb devices
$serial = 'emulator-5554'
& $adb -s $serial install -r -t app/build/outputs/apk/debug/app-debug.apk
& $adb -s $serial reverse --no-rebind tcp:18763 tcp:18763
& $adb -s $serial shell am start -W -n app.recall.pods.debug/app.recall.pods.MainActivity
```

4. In Add search for `http://127.0.0.1:18763/feed` and follow River Journal with Latest 3. Expect four known episodes, three downloads, no cover images and about 4.3 MB of audio. The first title is long, the second has notes only, the third has no text and the fourth remains streamable. Test `http://127.0.0.1:18763/fail` for failure recovery.
5. For Ask, open Models & providers, enter `http://127.0.0.1:18763` as the base URL, Fetch, select `fixture`, leave the key blank and save. Ask `rainfall`. The mock writes “Fixture answer [1].” and the app supplies the 0:12 citation. No real model is necessary.
6. Capture the changed screen in light and dark mode on the test emulator. Use the standard Android display and font controls or the commands below. Compare against the linked captures. Record width, text scale, task and outcome. Also check rotation, TalkBack reading order, keyboard visibility where relevant and that ongoing playback survives tab changes.

```powershell
# Use only on the disposable emulator. At 320 dpi, 720 px = 360 dp.
& $adb -s $serial shell wm density 320
& $adb -s $serial shell wm size 720x1280
& $adb -s $serial shell settings put system font_scale 1.0
& $adb -s $serial shell cmd uimode night no
# Repeat the affected flow at compact width and large text.
& $adb -s $serial shell wm size 640x1280
& $adb -s $serial shell settings put system font_scale 1.5
& $adb -s $serial shell cmd uimode night yes
& $adb -s $serial shell screencap -p /data/local/tmp/recall-check.png
& $adb -s $serial pull /data/local/tmp/recall-check.png build/recall-check.png
```

7. At the end remove only the mapping you created with `& $adb -s $serial reverse --remove tcp:18763`, stop the Node process with Ctrl+C and retire the test emulator. Keep screenshots of private feeds and real provider settings out of commits.

### Handoff after each ticket

```text
Ticket and commit or scoped diff
Changed files and user-visible behavior
Unit tests and debug build result
Device, width, font scale, theme and screenshot paths
Acceptance checks passed, failed or pending
Remaining risk and next eligible ticket
```
