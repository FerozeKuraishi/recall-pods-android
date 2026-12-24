# Ticket G2 · Let people download IBM Granite 4.0 350M, and tell checked downloads from imports

The built-in `GRANITE_4_350M_ID` entry in `ai/ModelCatalog.kt` has `downloadUrl = null`, so the picker only
offers Import. Point it at a pinned, checksummed file so it offers Download through the existing Gemma
download path (`work/ModelDownloadWorker.kt` → `Net.download`, which verifies SHA-256 before renaming the
`.part` file into place).

There is a second problem. The app treats "the spec has a sha256" as "this file was checked". Someone who
imported a file named `granite-4.0-350m.litertlm` before this change would suddenly count as a verified
download. Record verification explicitly instead, with a small marker file the download worker writes
after the checksum passed.

Paths are relative to the repo root; Kotlin sources live in `app/src/main/java/app/recall/pods/`.
Use EDIT blocks for existing files. Create `app/src/test/java/app/recall/pods/GraniteCatalogTest.kt` with a FILE block.

## 1. `ai/ModelCatalog.kt`
a. Change the 350M entry in place (same `id`, same `displayName`, same `fileName`, same `minRamMb`,
   license Apache-2.0 as now):
   - `provider = "IBM · LiteRT-LM (litert-community)"`
   - `downloadUrl = "https://huggingface.co/litert-community/granite-4.0-350m-litert-lm/resolve/6f1e9bce89b174930a79de82d0dcdede708f8c34/granite-4.0-350m_q8_ekv1280.litertlm"`
   - `sizeBytes = 468_209_584L`
   - `sha256 = "c8e9a29493f62b7c44461fb36980987c4c1454c75e95f57ba0539a8edc9dce76"`
   - `contextTokens = 1280`
   - `notes = "Ultra-light model for entry-level phones. IBM's Apache-2.0 model, converted to LiteRT-LM by litert-community on Hugging Face. It reads short passages (1,280 tokens)."`
   Leave the 1B entry exactly as it is (it stays import-only until its runtime is proven).
b. Add to `object ModelCatalog`:
   ```kotlin
   /** The marker the download worker leaves next to a file whose checksum it checked. */
   internal fun verifiedMarker(file: File): File = File(file.path + ".verified")

   /** Records that [file] matched [sha256] just now. The marker names the file's size and time, so any change voids it. */
   fun markVerified(file: File, sha256: String)
   // verifiedMarker(file).writeText("${sha256.trim().lowercase()} ${file.length()} ${file.lastModified()}")

   fun clearVerified(file: File)  // verifiedMarker(file).delete()

   /**
    * Whether [file] is the published file for [spec]: the download worker checked its checksum and the file
    * has not changed since. A same-name file the person imported has no marker, so it never counts, whatever its size.
    */
   fun isVerified(file: File, spec: ModelSpec): Boolean
   // false when spec.sha256 is null, the file is missing, or file.length() != spec.sizeBytes;
   // otherwise true only if the marker's trimmed text equals
   // "${spec.sha256.trim().lowercase()} ${file.length()} ${file.lastModified()}" (reading wrapped in runCatching → false)

   /**
    * Checks [file] against [spec]'s checksum now, for a file downloaded before markers existed. Hashing a large
    * file is slow, so this runs only when a model fails to start. A match is recorded.
    */
   fun verifyNow(file: File, spec: ModelSpec): Boolean
   // true if isVerified already; false if spec.sha256 is null, the file is missing or its length != spec.sizeBytes;
   // otherwise ok = runCatching { Net.sha256Hex(file).equals(spec.sha256.trim(), ignoreCase = true) }.getOrDefault(false);
   // if ok, runCatching { markVerified(file, spec.sha256) }; return ok
   ```
   (`Net` is `app.recall.pods.feed.Net`; `sha256Hex` is `internal` in the same module.) The marker name ends in
   `.verified`, so `all()` (which lists `.litertlm` files only) never shows it as a model.

## 2. `work/ModelDownloadWorker.kt`
Right after `Net.download(...)` returns successfully (before resetting the failure counter), add
`spec.sha256?.let { sha -> runCatching { ModelCatalog.markVerified(dest, sha) } }`. Nothing else changes.

## 3. `ai/AiRuntime.kt`
- `deleteModelFile`: also delete the marker (`ModelCatalog.clearVerified(file)`) before deleting the file.
- `importModelUri`: call `ModelCatalog.clearVerified(dest)` just before the `.part` file is renamed onto
  `dest`, so an imported file that replaces a downloaded one never inherits its marker.

## 4. `ai/CrashGuard.kt` · `openFailureMessage`
Change to `internal fun openFailureMessage(spec: ModelSpec, verified: Boolean): String` and update its doc
comment ("A file that was never checked may be damaged or not a LiteRT-LM model; a checked download points to the phone instead."):
- `!verified && spec.downloadUrl != null` → "This model file could not be opened. It may be damaged or not a LiteRT-LM model. Delete it and download it again, or choose another model."
- `!verified` otherwise → the existing text ("…Import it again, or choose another model.")
- `verified` → the existing "`${spec.displayName}` closed the app while starting…" text.

## 5. `ai/LiteRtLmBackend.kt`
- `status()`: pass `file != null && ModelCatalog.isVerified(file, spec)` → i.e.
  `BackendStatus.Unavailable(openFailureMessage(spec, ModelCatalog.isVerified(file, spec)))` inside the existing `file != null &&` branch.
- `ensureEngineLocked`: replace `val unverified = spec.sha256 == null` with
  `var verified = ModelCatalog.isVerified(file, spec)` (comment: "A file nobody checked is the likely cause when even CPU fails, so that failure is remembered.").
  The early `isFailed(open)` throw uses `openFailureMessage(spec, verified)`.
  In the failure branch: first `if (acc == Accelerator.CPU && !verified) verified = ModelCatalog.verifyNow(file, spec)`,
  then `if (acc != Accelerator.CPU || !verified) crashGuard.markFailed(key) else crashGuard.markSuccess(key)`.
  The final throw uses `if (!verified) openFailureMessage(spec, false) else "…could not be started on this phone…"` (same text as now).

## 6. Tests
a. `ModelOpenTest.kt`: update the four `openFailureMessage(...)` calls: `imported` → `openFailureMessage(imported, verified = false)`,
   `downloaded` → `openFailureMessage(downloaded, verified = true)`. No other change.
b. New `GraniteCatalogTest.kt` (JUnit 4, package `app.recall.pods`, JVM only):
   - The 350M entry has exactly the id, fileName, URL, size, sha256, `contextTokens == 1280`, license
     "Apache-2.0" above, and its notes mention "litert-community". The 1B entry still has `downloadUrl == null`.
   - `modelUi(ModelState(spec350m, selected = false, installed = false, Compatibility.RECOMMENDED, status = null, fileDownloadId = null, systemDownloading = false)).primary == ModelAction.DOWNLOAD`.
   - An existing import under the same name stays usable: with `installed = true` (and `BackendStatus.Ready`)
     primary is `ModelAction.USE` and secondary `ModelAction.DELETE`; nothing offers DOWNLOAD.
   - Markers, in a temp directory with `val spec = ModelCatalog.builtIn.first { it.id == ModelCatalog.GRANITE_4_350M_ID }.copy(sizeBytes = 3, sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")` (SHA-256 of "abc"):
     a file "abc" with no marker is not verified; after `markVerified` it is; after
     `file.setLastModified(file.lastModified() - 10_000)` it is not; after `markVerified` again then
     writing "abcd" (length changes) it is not; a spec copy with `sha256 = null` is never verified;
     `clearVerified` removes the marker.
   - `verifyNow`: a fresh "abc" file with no marker returns true and leaves a marker, so `isVerified` is true;
     a file "abd" (right size, wrong content) returns false and leaves no marker; a file "ab" returns false.
   - `openFailureMessage(spec350m, verified = false)` contains "download it again"; an imported spec
     (`downloadUrl = null`) gives the "Import it again" text; `verified = true` starts with "IBM Granite 4.0 350M closed the app".
   - A truncated download is never activated: a local `ServerSocket` (like `AiUtilsTest.downloadKeepsOnlyAFileThatMatchesItsChecksum`)
     answers `HTTP/1.1 200 OK\r\nContent-Length: 3\r\nConnection: close\r\n\r\nab` and closes; `Net.download(url, dest, expectedSha256 = <sha of abc>)`
     throws an `IOException` (use `assertThrows(java.io.IOException::class.java)`), and `dest` does not exist.

Do not change any other behavior, text or file. Do not add dependencies.
