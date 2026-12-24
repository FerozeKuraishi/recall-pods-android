# Ticket N3, part A · Honest download states (logic only, no Compose UI in this part)

Downloads can now wait because of the "Wi-Fi only" setting or because there is no usable connection
(`NetworkDecision.WAIT_FOR_WIFI` / `WAIT_FOR_CONNECTION`, see `DownloadPolicy.kt`). The app still says
"waiting for Wi-Fi" even when the phone is offline, shows a queued model download as "Downloading", and
never mentions a paused partial model file. Fix the state and wording; the screens come in part B.

## 1. `policy/DownloadGate.kt` and `policy/DownloadPolicy.kt` (EDIT blocks)
- `WifiOnlyBlocked` gets a reason: `class WifiOnlyBlocked(message: String = <same default text>, val reason: NetworkDecision = NetworkDecision.WAIT_FOR_WIFI) : IOException(message)`.
- `DownloadGate.checkNow()` throws `WifiOnlyBlocked(DownloadPolicy.waitingMessage(result), result)`.
- Add to `DownloadPolicy`:
  `fun usesDataPlan(facts: NetworkFacts?, wifiOnly: Boolean): Boolean = !wifiOnly && decide(facts, wifiOnly = false) == NetworkDecision.ALLOWED && decide(facts, wifiOnly = true) == NetworkDecision.WAIT_FOR_WIFI`
  (true only when a download would run now just because the user allowed any network: cellular,
  Ethernet, metered Wi-Fi.)
- Add a pure text helper to `DownloadPolicy`:
  `fun waitingNote(skipped: Int, reason: NetworkDecision?): String` → `""` when `skipped <= 0`;
  for `WAIT_FOR_CONNECTION`: `"$n will download at the next check once you're online."`; otherwise
  (`WAIT_FOR_WIFI` or null): `"$n will download at the next check on unmetered Wi-Fi. You can allow mobile data in Storage."`
  where `$n` is `"1 episode"` or `"$skipped episodes"`.

## 2. `data/Sync.kt` (EDIT blocks)
- `SyncResult` gets a last parameter `val waitingFor: NetworkDecision? = null`.
- In `refreshShow`, the `catch (e: WifiOnlyBlocked)` also stores `waitingFor = e.reason` (a local
  `var waitingFor: NetworkDecision? = null`), and both `SyncResult(...)` returns pass it as `waitingFor`
  (use named argument `waitingFor = waitingFor`). Import `app.recall.pods.policy.NetworkDecision`.

## 3. `ui/AppViewModel.kt` (EDIT blocks; it is long, so only EDIT)
a. Replace the three hand-written notes:
   - in `refresh()`: `(if (skipped > 0) " · $skipped waiting for Wi-Fi (change in Storage)" else "")` →
     `DownloadPolicy.waitingNote(skipped, results.firstNotNullOfOrNull { it.waitingFor }).let { if (it.isEmpty()) "" else " · $it" }`
   - in the subscribe flow and the episode-choice flow:
     `val wifiNote = if (skipped > 0) " $skipped waiting for Wi-Fi (change in Storage)." else ""` →
     `val wifiNote = DownloadPolicy.waitingNote(skipped, result?.waitingFor).let { if (it.isEmpty()) "" else " $it" }`
b. Live network state: add `var networkDecision by mutableStateOf(DownloadPolicy.decision(app)); private set`
   next to `wifiOnlyDownloads`. Add a private `ConnectivityManager.NetworkCallback` field whose
   `onAvailable`, `onLost` and `onCapabilitiesChanged` call
   `viewModelScope.launch(Dispatchers.Main) { networkDecision = DownloadPolicy.decision(app) }`.
   Register it in `init` with `(app.getSystemService(ConnectivityManager::class.java))?.registerDefaultNetworkCallback(callback)`
   inside `runCatching`, and unregister it in `override fun onCleared()` (add one; call `super.onCleared()`)
   inside `runCatching`. `updateWifiOnlyDownloads` also sets `networkDecision = DownloadPolicy.decision(app)`.
   Imports: `android.net.ConnectivityManager`, `android.net.Network`, `android.net.NetworkCapabilities`.
c. Queued vs running: add `var modelDownloadQueued by mutableStateOf(false); private set`. In
   `observeModelDownloads`, in the `ENQUEUED, RUNNING` branch set
   `modelDownloadQueued = info.state == WorkInfo.State.ENQUEUED`; set it to `false` wherever
   `downloadingModelId = null` is set in that function.
d. Paused partial files: add `var partialModels by mutableStateOf<Map<String, Long>>(emptyMap()); private set`.
   In `refreshAiState`'s IO block compute
   `allModels.filter { it.isFileBacked && it.downloadUrl != null }.mapNotNull { s -> ModelCatalog.fileFor(app, s)?.let { f -> File(f.path + ".part").length().takeIf { it > 0L }?.let { s.id to it } } }.toMap()`,
   add it to `AiSnapshot` as a new last field `partial: Map<String, Long>`, and assign
   `partialModels = state.partial`. (`AiSnapshot` is a private data class in this file; add the field
   there.) In `cancelModelDownload()` call `refreshAiState()` at the end so a paused file shows up.
   Import `java.io.File` if missing.
e. Mobile data warning before a model download: add
   `var meteredDownloadPrompt by mutableStateOf<ModelSpec?>(null); private set`. Change
   `fun downloadModel(spec: ModelSpec = activeModel)` to
   `fun downloadModel(spec: ModelSpec = activeModel, confirmedDataPlan: Boolean = false)`. After the
   `downloadUrl == null` check and before `downloadingModelId = spec.id`, add:
   `if (!confirmedDataPlan && DownloadPolicy.usesDataPlan(DownloadPolicy.currentFacts(app), wifiOnlyDownloads)) { meteredDownloadPrompt = spec; return }`.
   Add `fun confirmMeteredDownload() { val spec = meteredDownloadPrompt ?: return; meteredDownloadPrompt = null; downloadModel(spec, confirmedDataPlan = true) }`
   and `fun dismissMeteredDownload() { meteredDownloadPrompt = null }`. Never change the setting here.
f. Route to the setting: add `var downloadSettingsRequest by mutableStateOf(0); private set` and
   `fun openDownloadSettings() { downloadSettingsRequest++ }`.
g. `modelUi(spec)` passes the new `ModelState` fields (below):
   `downloadQueued = modelDownloadQueued, network = networkDecision, partialBytes = partialModels[spec.id] ?: 0L`.

## 4. `ui/ModelActions.kt` (send the whole new file)
- `enum class ModelAction` gets `DOWNLOAD_SETTINGS` at the end.
- `ModelState` gets three fields with defaults at the end:
  `val downloadQueued: Boolean = false, val network: NetworkDecision = NetworkDecision.ALLOWED, val partialBytes: Long = 0L`.
- In `modelUi`, replace the first rule (`spec.isFileBacked && s.fileDownloadId == spec.id -> ...Downloading...`)
  with these four, in this order:
  1. `spec.isFileBacked && s.fileDownloadId == spec.id && s.downloadQueued && s.network == NetworkDecision.WAIT_FOR_WIFI` →
     `ModelUi(selected, note("Waiting for unmetered Wi-Fi. It starts by itself, or allow mobile data in download settings."), ModelAction.PAUSE, ModelAction.DOWNLOAD_SETTINGS)`
  2. same but `WAIT_FOR_CONNECTION` →
     `ModelUi(selected, note("Offline. The download starts by itself when you're back online."), ModelAction.PAUSE)`
  3. `spec.isFileBacked && s.fileDownloadId == spec.id && s.downloadQueued` →
     `ModelUi(selected, note("Queued. It starts in a moment."), ModelAction.PAUSE, progress = true)`
  4. `spec.isFileBacked && s.fileDownloadId == spec.id` → the existing Downloading rule unchanged.
- Add a rule immediately before the final `else -> ...DOWNLOAD` and after the `s.fileDownloadId != null`
  rule: `s.partialBytes > 0L -> ModelUi(selected, note("Paused at ${formatBytes(s.partialBytes)}" + (if (spec.sizeBytes > 0L) " of ${formatBytes(spec.sizeBytes)}" else "") + ". Downloading continues from there."), ModelAction.DOWNLOAD)`.
  (`formatBytes(Long)` is a top-level function in the same package, `ui/MemorySaverScreen.kt`.)
- Import `app.recall.pods.policy.NetworkDecision`.

## 5. Tests
- `app/src/test/java/app/recall/pods/ModelActionsTest.kt`: ADD tests (EDIT block appending before the
  final closing brace; keep existing tests). Read how the file builds a `ModelState`/spec and reuse it.
  Cover: queued + WAIT_FOR_WIFI → note starts "Waiting for unmetered Wi-Fi", primary PAUSE, secondary
  DOWNLOAD_SETTINGS, progress false; queued + WAIT_FOR_CONNECTION → note starts "Offline", no secondary;
  queued + ALLOWED → "Queued", progress true; running (downloadQueued false) → existing Downloading note;
  a not-installed downloadable model with `partialBytes = 1_000_000` and no active download → primary
  DOWNLOAD and note contains "Paused at".
- `app/src/test/java/app/recall/pods/DownloadGateTest.kt`: ADD (EDIT before the final brace):
  the thrown `WifiOnlyBlocked.reason` equals the decision; `waitingNote(0, null) == ""`;
  `waitingNote(1, WAIT_FOR_CONNECTION)` starts with "1 episode will download" and mentions "online";
  `waitingNote(3, WAIT_FOR_WIFI)` starts with "3 episodes" and mentions "unmetered Wi-Fi";
  `usesDataPlan`: unmetered validated cellular with wifiOnly=false → true; metered Wi-Fi with
  wifiOnly=false → true; unmetered Wi-Fi → false; wifiOnly=true → false; offline → false. Build
  `NetworkFacts(internet, validated, captivePortal, wifi, cellular, ethernet, otherTransport, vpn, notMetered)`
  positionally or by name.
