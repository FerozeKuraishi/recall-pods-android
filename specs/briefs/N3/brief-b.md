# Ticket N3, part B · Screens for the download states (Compose UI)

Part A is done and compiles except for one `when`. The view model (`AppViewModel`, not shown; trust
these members) now has:
- `networkDecision: NetworkDecision` (ALLOWED, WAIT_FOR_WIFI, WAIT_FOR_CONNECTION), live
- `wifiOnlyDownloads: Boolean` and `fun updateWifiOnlyDownloads(wifiOnly: Boolean)` (existing)
- `meteredDownloadPrompt: ModelSpec?`, `fun confirmMeteredDownload()`, `fun dismissMeteredDownload()`
- `downloadSettingsRequest: Int` (a counter) and `fun openDownloadSettings()`
`ModelAction` has a new value `DOWNLOAD_SETTINGS`, used as a row's `secondary` action.
`NetworkDecision` is in `app.recall.pods.policy`. `formatBytes(Long)` is in package `app.recall.pods.ui`.

## 1. `ui/AiModelsDialog.kt` → `ModelActions` composable (EDIT blocks)
- The `when (ui.primary)` must be exhaustive: add
  `ModelAction.DOWNLOAD_SETTINGS -> QuietButton("Download settings", { vm.openDownloadSettings() })`.
- After the existing `if (ui.secondary == ModelAction.DELETE) ...` line, add
  `if (ui.secondary == ModelAction.DOWNLOAD_SETTINGS) QuietButton("Download settings", { vm.openDownloadSettings() })`.
Nothing else in that file changes.

## 2. `MainActivity.kt` → `AppRoot` (send the whole file)
- Route to the setting: add
  `LaunchedEffect(vm.downloadSettingsRequest) { if (vm.downloadSettingsRequest > 0) { showAiModels = false; tab = Tab.Storage; vm.selectShow(null) } }`
  next to the other `LaunchedEffect`s.
- Mobile data confirmation: right after the line that shows `AiModelsDialog(vm) { showAiModels = false }`
  (so it draws on top of it), add a dialog in the same style as the app's other `AlertDialog`s
  (`containerColor = c.surface`, title with `MaterialTheme.typography.headlineSmall`, body in `c.muted`,
  `TextButton`s):
  ```
  vm.meteredDownloadPrompt?.let { spec ->
      AlertDialog(
          onDismissRequest = { vm.dismissMeteredDownload() },
          title = "Download over mobile data?",
          text = (if (spec.sizeBytes > 0L) "${spec.displayName} is ${formatBytes(spec.sizeBytes)}. " else "") +
                 "You're not on unmetered Wi-Fi, so this can use your data plan or a metered hotspot. " +
                 "You can also wait and download it on Wi-Fi.",
          confirm = TextButton "Download now" -> vm.confirmMeteredDownload(), text color c.accent,
          dismiss = TextButton "Not now" -> vm.dismissMeteredDownload(), text color c.text,
      )
  }
  ```
  Add the imports this needs (`androidx.compose.material3.AlertDialog`, `TextButton`,
  `MaterialTheme`, `app.recall.pods.ui.formatBytes` if not already imported). Keep everything else.

## 3. `ui/MemorySaverScreen.kt` → the "Downloads" card (EDIT blocks)
Replace the single `CleanupToggle(title = "Wi-Fi only downloads", ...)` with a choice of two options,
inside the same `RecallCard` after `Eyebrow("Downloads")` and the spacer:
- A `Column(Modifier.selectableGroup())` with two rows. Each row:
  `Row(Modifier.fillMaxWidth().selectable(selected = ..., role = Role.RadioButton, onClick = ...).padding(vertical = 8.dp), verticalAlignment = Alignment.Top)`
  containing `RadioButton(selected = ..., onClick = null, colors = RadioButtonDefaults.colors(selectedColor = c.accent))`,
  a `Spacer(Modifier.width(10.dp))` and a `Column(Modifier.weight(1f))` with the title
  (`fontSize = 15.sp, color = c.text`) and the detail (`fontSize = 12.sp, lineHeight = 17.sp, color = c.muted`).
  - Option 1 (selected when `vm.wifiOnlyDownloads`): title "Unmetered Wi-Fi only",
    detail "Recommended. Waits on mobile data, Ethernet, hotspots and other metered Wi-Fi."
  - Option 2 (selected when `!vm.wifiOnlyDownloads`): title "Any network, including mobile data",
    detail "Can use your data plan. AI models show their size and ask first."
  - `onClick` calls `vm.updateWifiOnlyDownloads(true/false)` ONLY if that option is not already
    selected (tapping the current choice changes nothing).
- Below the rows: `Text("Applies to episode audio, transcripts and AI model files. Streaming, search, feed checks and artwork use any connection. Android sets up Gemini Nano on its own.", fontSize = 11.sp, lineHeight = 16.sp, color = c.muted)`.
- Then a status line, `fontSize = 12.sp`, color `c.ochre` when waiting else `c.muted`:
  ALLOWED → "Right now: downloads can run.", WAIT_FOR_WIFI → "Right now: waiting for unmetered Wi-Fi.",
  WAIT_FOR_CONNECTION → "Right now: offline. Downloads wait until you're online."
- Imports as needed: `androidx.compose.foundation.selection.selectable`,
  `androidx.compose.foundation.selection.selectableGroup`, `androidx.compose.ui.semantics.Role`,
  `androidx.compose.material3.RadioButton`, `androidx.compose.material3.RadioButtonDefaults`,
  `androidx.compose.foundation.layout.width`, `app.recall.pods.policy.NetworkDecision` — only the ones
  not already imported (check the file's import list).
