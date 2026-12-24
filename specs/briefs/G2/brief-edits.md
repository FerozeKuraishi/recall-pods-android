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
Use EDIT blocks only, for these six files: `ai/ModelCatalog.kt`, `work/ModelDownloadWorker.kt`, `ai/AiRuntime.kt`, `ai/CrashGuard.kt`, `ai/LiteRtLmBackend.kt`, `app/src/test/java/app/recall/pods/ModelOpenTest.kt`. Implement every function body yourself; leave nothing for later. (A separate step writes the new test file; do not write it.)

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

Do not change any other behavior, text or file. Do not add dependencies.
