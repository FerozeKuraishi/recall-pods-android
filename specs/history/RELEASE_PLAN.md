# Recall Pods · Release plan for downloads, diagnostics and Granite

**Start with L1 and N1.** Gemini's draft can put podcast titles and search terms in diagnostic logs. Its “Wi-Fi only” check can allow unmetered cellular data. Fix those risks before shipping. Then put a direct Hugging Face download on each compatible Granite row, starting with 350M.

## Handoff to Claude, Gemini or local Qwen

**Baseline, 22 December 2026.** Reviewed `7519e0c` plus the uncommitted 0.1.1 (2) changes. Debug assembly succeeded and all 110 JVM tests passed on a fresh run. The new behavior has been reviewed in code. Network changes, crash recovery, email clients and Granite inference still need device tests.

**Check the checkout first.** Run `git status --short` and look for `policy/DownloadPolicy.kt`, `diag/AppLogs.kt`, `ui/LogReportDialog.kt` and `DownloadAndLogsTest.kt`. They were untracked during review. The related UI, sync, worker, manifest and policy edits were also outside HEAD. Use the working tree or a branch that includes the full Gemini patch. A checkout with only this plan lacks that work. If absent, report which baseline is missing and continue independent Granite tasks. Preserve existing edits. Never stage the whole tree.

### Copy this prompt for one ticket

> Implement only ticket L1 in RELEASE_PLAN.md. Read the baseline, that ticket, its prerequisites and the verification section. Inspect the named functions and direct callers. Show the failing case with synthetic data, make the smallest correction, then run the focused checks. Keep unrelated edits intact. Do not publish, send email, use real credentials or fetch model weights for unit tests. Return the ticket ID, changed files, test results, untested cases and the next eligible ticket. If you cannot edit files, provide a unified diff and the exact checks to run.

Replace L1 with the desired ID. For a small Qwen context, paste the prompt, one ticket and just the named functions, imports and test cases. Include the matching file record for G tickets. Let the next model read the previous diff. Claude or Gemini can execute the same tickets sequentially and review the cross-file cases. A local Qwen model with enough context can also do the integration work.

| Order | Good first tasks for local Qwen | Integration and review |
| --- | --- | --- |
| 1 · Protect user data | L1, N1 | L2, N2 |
| 2 · Finish the controls | L3, N3 | L4, N4 |
| 3 · Add direct downloads | G1, G2 | G3, G4, G5 |
| 4 · Release | D1 | V1 |

Use one ticket per change. Run sequentially where tickets share `ui/AppViewModel.kt`, `ui/Screens.kt` or a test file. Kotlin paths below start at `app/src/main/java/app/recall/pods/`. Test names refer to `app/src/test/java/app/recall/pods/`.

### Print one assignment for a small local model

Run this optional PowerShell block from the repository root. Change the first line to pick a ticket. It prints text locally and makes no model or network calls. Give a chat-only model the named source excerpts too.

```powershell
$id = 'L1'
$plan = (Get-Content -Raw -Encoding utf8 -LiteralPath specs/history/RELEASE_PLAN.md).Replace("`r", "")
$section = ($plan -split '(?m)^###? ') | Where-Object { $_.StartsWith("$id · ") }
if (-not $section) { throw 'Choose an ID from the table above' }
($plan -split "\n" | Where-Object { $_.StartsWith('> Implement only ticket') }).Replace('L1', $id)
$plan -split "\n" | Where-Object { $_.StartsWith('**Check the checkout') -or $_.StartsWith('Use one ticket') }
if ($id.StartsWith('N')) { $plan -split "\n" | Where-Object { $_.StartsWith('**Proposed behavior') } }
if ($id.StartsWith('G')) { ($plan -split '(?m)^### ') | Where-Object { $_.StartsWith('Files verified') } }
$section.Trim()
if ($id -ne 'V1') { '.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain' }
```

## Diagnostic email

Keep the existing opt-in email draft, copy fallback, local rolling log and next-launch recovery. Keep diagnostic email separate from the in-app AI content reporting service.

### L1 · Remove private data at the source

- **Read** `diag/AppLogs.kt` (`formatEntry`, `record`, `scrub`) and `DownloadAndLogsTest.kt`. Search callers with `rg -n 'AppLogs.record|postError\(' app/src/main`.
- **Change** the recorder to accept bounded event codes, component, time, exception class, safe status codes and app-owned stack frames. Write synthetic sentinel tests first. Never persist raw messages, throwable text, URLs, titles, model filenames, server addresses, search text or content. The current regexes miss ordinary text, URL query secrets and some header formats. Remove the raw throwable passed to `Log.w`. Apply the same rules before disk, Logcat, copy and email. Handle existing unsafe logs before they can be exported.
- **Pass** when sentinels for a private feed URL, signed link, title, query, prompt, arbitrary API key, Basic/Bearer header and nested exception are absent from every output. Keep a useful error code and frame. Preserve the 32 KiB rolling cap and 20,000-character report limit, including multibyte input.

### L2 · Separate user messages from diagnostic events · after L1

- **Read** `ui/AppViewModel.kt` (`postError`, search, subscription, server probe, Ask and summary catches), `data/Sync.kt`, `work/ModelDownloadWorker.kt` and `play/PlaybackService.kt`.
- **Change** each caller to record a safe event once. Today search logs the query, sync logs show and episode titles, the probe logs the base URL, and some network exceptions contain the entire URL. Keep useful recovery directions on screen. Replace raw error text passed through WorkManager output. Exclude ordinary cancellation, waiting for Wi-Fi and user dismissal.
- **Pass** when one failed private feed or server request produces one useful event with none of L1's sentinels. Exercise playback, a failed model download and a cancelled download.

### L3 · Let users inspect and erase the exact report · after L1

- **Read** `ui/LogReportDialog.kt`, `diag/AppLogs.kt` (`buildReport`, `openEmail`, `clear`), `ui/PolicyDialog.kt`. Use the preview pattern from `ui/ReportDialog.kt`.
- **Change** “Email logs” to open a review screen with recipient, optional bounded note, readable report preview, **Open email app**, **Copy logs** and **Clear saved logs** with confirmation. Build one sanitized snapshot off Main. Use it unchanged for both actions, updating only for deliberate note edits. Explain that a note is shared. Mark copied data sensitive. Handle unavailable clipboard, no email app, invalid recipient and empty reports.
- **Pass** when a new event arriving after preview cannot silently change the draft. Verify copy and email match the preview, cancellation sends nothing, and clearing removes files and the pending banner through relaunch. Never claim delivery from opening a draft.

### L4 · Make recovery reliable · after L2 and L3

- **Read** `MainActivity.kt` (`AppRoot`), `RecallApp.kt` and `diag/AppLogs.kt` (`install`, `writeJavaCrash`, `captureHistoricalCrash`).
- **Change** the snackbar event lifecycle. `LaunchedEffect(vm.message)` clears its own key before `showSnackbar` returns, which can [cancel the effect](https://developer.android.com/develop/ui/compose/side-effects). Consume an identified event once after handling it. Keep the crash banner until a deliberate dismissal or successful handoff. Opening and cancelling the review must leave it accessible.
- Install the uncaught handler promptly, keep crash-path writes minimal and bounded, and always delegate to the previous handler. Move history and ordinary file I/O off Main. Avoid `readLines().take(...)`, which reads the entire trace. [Native tombstones are protobuf](https://developer.android.com/reference/android/app/ApplicationExitInfo#getTraceInputStream()). Prefer safe exit metadata. Treat low-memory eviction separately from crashes.
- **Pass** when repeated identical errors show actionable snackbars and an injected prior crash appears once after restart. Test dismiss, rotation, no email client, null/large traces, ANR, native exit and low memory. No automatic outbound action. Use debug fixtures only.

## Downloads over Wi-Fi or mobile data

**Proposed behavior.** Keep the current default and saved preference. Offer **Unmetered Wi-Fi only** by default and **Any network, including mobile data** as the opt-in. Explain metered Wi-Fi explicitly. Restrict app-managed offline audio, transcript fetches and model files. Keep deliberate streaming, directory search, feed metadata and artwork separate. Android controls Gemini Nano setup. Do not promise that this switch controls all device traffic.

### N1 · Define one network decision

- **Read** `policy/DownloadPolicy.kt` and `DownloadAndLogsTest.kt`. Android distinguishes [network transport from metering](https://developer.android.com/develop/connectivity/network-ops/reading-network-state). `isMetered` currently treats lookup failure as unmetered.
- **Change** the pure decision to take connectivity, Wi-Fi transport, metering and the preference. Return allowed, waiting for Wi-Fi or offline/unknown. Read the active network's capabilities. Fail closed for unknown state in restricted mode. Preserve the existing preference key and default.
- **Pass** with the matrix below. Include VPN over Wi-Fi, VPN over cellular and an ambiguous underlying transport. Never infer Wi-Fi just from zero cost.

| Active connection | Restricted | Any network |
| --- | --- | --- |
| Usable unmetered Wi-Fi | Start | Start |
| Metered Wi-Fi | Wait | Start |
| Cellular, even if unmetered | Wait | Start |
| Ethernet | Wait | Start |
| Offline, captive portal or unknown connectivity | Wait | Wait |

### N2 · Enforce the policy throughout a transfer · after N1

- **Read** `data/Sync.kt` (`download`, `refreshShow`, `downloadEpisode`, `indexText`), `feed/Net.kt` (`download`) and `work/ModelDownloadWorker.kt`.
- **Change** the current once-per-batch check to recheck before each transfer and cancel promptly on loss of eligibility. Include manual, subscribe, episode selection, periodic and resume paths. The transcript fetch after a skipped batch currently bypasses the check. Defer that fetch without permanently suppressing a later transcript. Keep local show-note indexing available.
- Preserve model `.part` files, free-space checks, range resume and final SHA-256 verification. Never mark partial audio complete. A policy pause is a waiting state, outside the failure retry budget.
- **Pass** on a throttled synthetic download when Wi-Fi switches to cellular between episodes and mid-file. Watch bytes stop, verify no next transfer starts, restore Wi-Fi and verify one complete file. Also tighten the preference mid-download.

### N3 · Explain waiting and mobile cost · after N1

- **Read** `ui/MemorySaverScreen.kt`, `ui/ModelActions.kt`, `ui/AiModelsDialog.kt` and `ui/AppViewModel.kt` (`observeModelDownloads`). Queued and running work currently share a “Downloading” state.
- **Change** the Storage setting to display the two choices and their scope. Show **Waiting for Wi-Fi**, **Offline**, **Downloading**, **Paused** or **Retry** at the affected row. Include a route to the setting. Warn about the actual model size before a metered download. Never change the global choice from an incidental tap.
- **Pass** when a blocked manual episode offers an honest retry or a real queued job. A skipped item must not be described as queued unless it will resume. Verify compact screens, large text and accurate progress on both Ask and the picker.

### N4 · Reconcile queued jobs without duplication · after N2 and N3

- **Read** `work/RefreshWorker.kt`, `work/ModelDownloadWorker.kt` and `ui/AppViewModel.kt` (`updateWifiOnlyDownloads`, `observeModelDownloads`). The current toggle replaces unique model work using a transient UI ID. `infos.firstOrNull()` can pick a finished record.
- **Change** scheduling to reconcile persisted unfinished work by ID and model tag, including after process death. Use [WorkManager constraint updates](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/update-work) where appropriate. Retain the running transfer guard from N2. Wake eligible pending work when connectivity returns. Do not revive paused work or create competing writers to the same partial file.
- **Pass** after repeated toggles, pause, relaunch, loss of connectivity and process restart. Verify one periodic refresh, at most one active model job, and no lost partial file or endless retry loop.

## Direct Granite downloads from Hugging Face

Both built-in Granite entries in `ai/ModelCatalog.kt` have `downloadUrl = null`. That selects **Import** in `ui/ModelActions.kt`. Reuse the Gemma download pipeline. The listener should be able to tap **Download** in the picker without finding a file, signing in or pasting a token.

### Files verified for planning

These are community conversions of the two existing IBM models. On 22 December 2026, anonymous HTTPS requests for bytes 0–15 returned HTTP 206 for both pinned files. The sizes and SHA-256 values below are publisher metadata. Full-file hash checks and inference on Android are outstanding.

| Catalog entry | Pinned download and provenance | Bytes | Runtime constraint |
| --- | --- | ---: | --- |
| `GRANITE_4_350M_ID` | [350M bundle](https://huggingface.co/litert-community/granite-4.0-350m-litert-lm/resolve/6f1e9bce89b174930a79de82d0dcdede708f8c34/granite-4.0-350m_q8_ekv1280.litertlm) · [litert-community model card](https://huggingface.co/litert-community/granite-4.0-350m-litert-lm) | 468209584 | 1,280-token maximum. Validate CPU first. |
| `GRANITE_4_1B_ID` | [1B bundle](https://huggingface.co/nchapman/granite-4.0-1b-litert-lm/resolve/6dc482c13e6158a3b74ef529148dba7811f4a706/granite-4.0-1b_dynamic_wi4b32_afp32_cal.litertlm) · [nchapman model card](https://huggingface.co/nchapman/granite-4.0-1b-litert-lm) | 1042268160 | Up to 4,096 tokens. Requires LiteRT-LM 0.19.0 or newer. The app uses 0.17.1. |

- **350M SHA-256** `c8e9a29493f62b7c44461fb36980987c4c1454c75e95f57ba0539a8edc9dce76`
- **1B SHA-256** `3a50469296efb6ff08f9c150717ceba5f60adb38b00a97bf65f7aa2e575138a4`

### G1 · Give the 350M model a safe prompt budget

- **Read** `ai/Features.kt` (`windowCharsForContext`, `excerptCharsForContext`, Ask retrieval and summary merge), `ai/DeviceProfiler.kt` and `AiUtilsTest.kt`.
- **Change** the current 1,968-token floor and fixed five-excerpt assumption for small contexts. Reserve space for instructions, chat formatting, question, titles, citations and output. Bound the final merge as well as each chunk. Keep citation numbers aligned with included excerpts. Keep overflow protection and existing larger-model behavior.
- **Pass** with 1,280-, 2,048-, 4,096- and 8,192-token tests, long titles, long questions and multilingual transcripts. Test the actual 350M tokenizer/runtime in G5. Character estimates alone cannot establish token fit.

### G2 · Add the 350M catalog entry to the download path · after G1

- **Read** `ai/ModelCatalog.kt`, `ai/AiRuntime.kt` (`importModelUri`), `ai/LiteRtLmBackend.kt` and `AiUtilsTest.kt`.
- **Change** the existing entry in place. Set its pinned URL, exact bytes, checksum and `contextTokens = 1280`. Keep the stable ID, disclose the conversion source and license, and retain custom import. Distinguish prior user imports from verified downloads. File size alone and the presence of `spec.sha256` do not establish that a same-name file was checked. Avoid overwriting user files or exposing them as verified.
- **Pass** when catalog tests require the exact 350M metadata and the missing supported model offers Download. An existing custom import remains usable. Reject corrupted and truncated downloads before activation.

### G3 · Prove runtime compatibility before enabling 1B

- **Read** `app/build.gradle.kts`, `ai/LiteRtLmBackend.kt` and `ai/CrashGuard.kt`. Isolate the dependency change from the catalog edit. Evaluate a pinned compatible stable release from [Google Maven](https://dl.google.com/dl/android/maven2/com/google/ai/edge/litertlm/litertlm-android/maven-metadata.xml), starting with 0.19.1. Recheck minimum SDK, APIs, native libraries and 16 KB compatibility.
- **Pass** when a physical ARM64 phone opens the pinned 1B candidate via test import, answers a question and summarizes on CPU. Exercise GPU fallback, cancellation, unload and an existing Gemma model. If this fails, keep 1B disabled with a reason, record the failure and proceed with 350M independently.

### G4 · Finish the picker and 1B catalog · after G2, N4 and G3 for 1B

- **Read** `ui/AiModelsDialog.kt` (`ModelCatalogRow`, `ModelActions`), `ui/ModelActions.kt`, `ui/AppViewModel.kt`, `work/ModelDownloadWorker.kt` and `ai/ModelCatalog.kt`.
- **Change** 1B using the same metadata rules as G2 only after G3 passes. Show the source, local use, formatted size and one primary action. Use **Download → Waiting or progress → Verify → Use**. Keep **Import a model file** as a secondary option. Do not silently replace the working model when Download is tapped. Verify before switching. Keep unsupported devices, low memory, insufficient storage, pause/resume, delete and retry understandable.
- Download these public files anonymously. Never pass a stored token to a different host on redirect. Retain the existing authenticated path for models that need it. Preserve checksums and the single-download rule.
- **Pass** in `ModelActionsTest.kt` and `AiUtilsTest.kt` for both eligible rows, another active download, no token, wrong hash, storage failure, existing imports and an unavailable runtime. Check Ask uses the same actions.

### G5 · Verify real files and the complete path · after G4

With an approved test device and network, download each enabled file from the picker. Compare its full SHA-256 with the record above. Interrupt, resume, restart the app, disconnect the network, ask a cited question and summarize a long episode. Check **Use**, delete, re-download and return to the previous model. Record device, ABI, runtime, backend, elapsed time and failure reason. Withhold any failing entry independently. Never substitute another Granite variant, GGUF or safetensors file under these IDs.

## Verification and release

### D1 · Match the disclosures to the final behavior

After L4, N4 and the enabled Granite work, reconcile `docs/legal/privacy-policy.md`, `README.md` and `store-listing/PLAY_CONSOLE_GUIDE.md`. Document the download default and scope, diagnostic fields, local retention, preview, copy, deletion, support recipient and user-initiated email. Check [Android logging guidance](https://developer.android.com/privacy-and-security/risks/log-info-disclosure) and [Play Data safety guidance](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en). Run `UxHelpersTest.kt` and compare the bundled and public policy. Keep owner decisions explicit.

### V1 · Run checks and record evidence

Run from the repository root with JDK 17 and Android SDK 37. For one local ticket, replace the test filter with its suite. Use `./gradlew` on macOS or Linux.

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "*DownloadAndLogsTest" --console=plain
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain
git diff --check
git status --short
```

Use `node scripts/ux-fixture.cjs` for synthetic episodes and AI. On a disposable debug emulator, reverse device ports 18763 and 11434 to host port 18763. Add `http://127.0.0.1:18763/feed` and choose `fixture` at `http://127.0.0.1:11434`. Use a separate throttled local response for interruption tests. Never exercise these tests on a listener's library.

**Keep the previous release fixes covered.** The earlier R1–R5 work and follow-ups were merged after `162f00d`. Recheck these behaviors on the final candidate before reopening any old ticket.

| Existing change | Regression check |
| --- | --- |
| R1 · `b08d534` | Probe a second server with a fake key saved for the first. No key or in-flight job crosses destinations. |
| R2 · `312ff04` | Ask “rainfall”, unsubscribe, then follow a different synthetic show. The old citation vanishes and the new show starts at zero even after restart. |
| R3 · `8ee2d36` | Save a summary, disconnect only the model port, rewrite and relaunch. The original survives. |
| R4 · `87f5f33` | Test both AI reports without an email client. Verify retry and receipt with an authorized test receiver. Diagnostic email remains independent. |
| R5 · `c0ab7cc` | Confirm the updated disclosures and live policy reflect the actual release configuration. |

For a production candidate use the real configured HTTPS report endpoint. Keep the missing-report override out of production. Run the following only after the debug checks.

```powershell
.\gradlew.bat :app:testDebugUnitTest --rerun :app:lintRelease :app:bundleRelease :app:assembleRelease --console=plain
Get-FileHash app/build/outputs/bundle/release/app-release.aab -Algorithm SHA256
```

Record the commit, version, bundle hash, signatures, lint and test counts. Repeat [16 KB packaging and runtime checks](https://developer.android.com/guide/practices/page-sizes), clean install and upgrade, background playback and model download with notifications denied. The owner verifies live reporting, the upload key, version code availability, listing and [foreground service declarations](https://support.google.com/googleplay/android-developer/answer/13392821) before internal testing. Report outstanding device or Console checks as pending. This plan authorizes no upload.
