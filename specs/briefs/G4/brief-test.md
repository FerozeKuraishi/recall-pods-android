# Ticket G4 · tests for the model picker flow

The production code already has these (do not change it):
- `ui/ModelActions.kt`: `ModelState(spec, selected, installed, compatibility, status, fileDownloadId, systemDownloading, downloadQueued = false, network = NetworkDecision.ALLOWED, partialBytes = 0L, verifying = false)`;
  `modelUi(state)`; `internal fun switchAfterDownload(activeReady: Boolean, downloadedVerified: Boolean): Boolean = !activeReady && downloadedVerified`.
  While the downloading file is being checked (`fileDownloadId == spec.id && verifying`), `modelUi` returns
  note containing "Checking the download", `progress = true`, `primary = null`.
- `work/ModelDownloadWorker.kt` companion: `downloadToken(spec, savedToken): String?` (trimmed token only when
  `spec.requiresToken` and not blank, else null); `hasRoom(sizeBytes, partBytes, freeBytes): Boolean`
  (remaining = max(0, size - part); true when remaining == 0 or free >= remaining + 256 MiB);
  `failureText(code, status, modelName)`; `ERR_NO_SPACE`, `ERR_CHECKSUM`.
- `feed/Net.kt`: `Net.download(url, dest, onProgress, bearerToken, resume, expectedSha256, onVerifying: () -> Unit = {})`;
  `onVerifying` runs once, before the checksum is computed, only when `expectedSha256` is not blank.
- `ai/ModelCatalog.kt`: `ModelCatalog.builtIn`, ids `GRANITE_4_350M_ID`, `GRANITE_4_1B_ID`. The 350M entry has a
  `downloadUrl`; the 1B entry has `downloadUrl = null`.

Use EDIT blocks that append new `@Test` functions at the end of two existing classes (anchor on each file's last
closing lines). Files: `app/src/test/java/app/recall/pods/ModelActionsTest.kt` and
`app/src/test/java/app/recall/pods/AiUtilsTest.kt`. Add any imports you need with a separate EDIT on the import block.
Reuse the existing helpers in each file (`state(...)` in ModelActionsTest, the `ServerSocket` pattern in AiUtilsTest).
Every test must be able to fail: assert concrete values, never `assertTrue(x || !x)`.

## ModelActionsTest.kt (append)
1. `a download being checked shows progress and offers no pause`: `modelUi(ModelState(file, false, false, Compatibility.COMPATIBLE, null, "file", false, verifying = true))`
   → progress true, primary null, note contains "Checking the download". Same with `verifying = true` but
   `fileDownloadId = "other"` → note contains "Another model is downloading" (verifying only applies to its own row).
2. `the 350M row offers Download then Use`: spec = `ModelCatalog.builtIn.first { it.id == ModelCatalog.GRANITE_4_350M_ID }`.
   Not installed, not selected, no download → primary DOWNLOAD. Installed, not selected → primary USE, secondary DELETE.
   Installed and selected with `BackendStatus.Ready` → label "Selected · ready", primary null.
3. `the 1B row stays import-only`: the 1B built-in, not installed → primary IMPORT; while the 350M file downloads
   (`fileDownloadId = GRANITE_4_350M_ID`) the 1B row still offers IMPORT (importing is not a download).
4. `another active download blocks a second one`: 350M row with `fileDownloadId = ModelCatalog.GEMMA_4_E2B_ID` →
   primary null, progress false, note contains "Another model is downloading".
5. `an unavailable runtime offers neither download nor use`: 350M row, `Compatibility.UNSUPPORTED`,
   `BackendStatus.Unavailable("No LiteRT-LM on this phone.")` → primary null, note contains "No LiteRT-LM on this phone."
6. `an imported file can be used or deleted and never downloaded`: an imported spec
   `ModelSpec("imported:x.litertlm", "x", "Imported · LiteRT-LM", RuntimeKind.LITERT_LM, fileName = "x.litertlm", sizeBytes = 50_000_000)`
   installed, not selected → primary USE, secondary DELETE; not installed → primary IMPORT.
7. `a working model is never replaced after a download`: `switchAfterDownload(activeReady = true, downloadedVerified = true)` is false;
   `(false, true)` is true; `(false, false)` is false; `(true, false)` is false.

## AiUtilsTest.kt (append)
8. `publicModelsDownloadWithoutAToken`: for every `ModelCatalog.builtIn` entry with a `downloadUrl`,
   `requiresToken` is false and `ModelDownloadWorker.downloadToken(spec, "hf_saved")` is null. A copy with
   `requiresToken = true` gets `"hf_saved"` from `downloadToken(copy, " hf_saved ")`, and null from `downloadToken(copy, "  ")`.
9. `aPublicDownloadSendsNoAuthorizationHeader`: start a loopback `ServerSocket` like `aDownloadTokenIsOnlySentOverHttps`,
   record the request's `Authorization` line, answer `abc`. Download with
   `bearerToken = ModelDownloadWorker.downloadToken(publicSpec, "hf_dummy")` where publicSpec is the 350M built-in.
   Assert the recorded header is null (and that the file text is "abc").
10. `storageIsCheckedBeforeDownloading`: with `mib = 1024L * 1024`: `hasRoom(500 * mib, 0, 700 * mib)` false;
    `hasRoom(500 * mib, 0, 756 * mib)` true; `hasRoom(500 * mib, 400 * mib, 356 * mib)` true;
    `hasRoom(500 * mib, 400 * mib, 355 * mib)` false; `hasRoom(500 * mib, 500 * mib, 0)` true;
    `hasRoom(500 * mib, 600 * mib, 0)` true. `failureText(ERR_NO_SPACE, 0, "IBM Granite 4.0 350M")` contains
    "Not enough free storage" and "IBM Granite 4.0 350M".
11. `aWrongHashIsReportedAndCheckingIsAnnounced`: loopback server answering `abc` (several accepts, like
    `downloadKeepsOnlyAFileThatMatchesItsChecksum`). Count `onVerifying` calls with an `AtomicInteger` or a var:
    correct sha (`ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad`) → called exactly once and file
    is "abc"; wrong sha (`"0".repeat(64)`) → throws `DownloadRejected`, called exactly once, no file and no `.part`;
    no sha (`expectedSha256 = null`) → called 0 times. `failureText(ERR_CHECKSUM, 0, "M")` contains "damaged".
