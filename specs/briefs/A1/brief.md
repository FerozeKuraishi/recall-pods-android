# Ticket A1, step 2 · Make packages depend in one direction (POD-WU-15, POD-ADR-009)

`ArchitectureTest` fails because lower packages import higher ones. Move code so that it passes. This is a
refactor: nothing the listener sees may change, and no other test may change except its imports.

Kotlin sources live in `app/src/main/java/app/recall/pods/`, tests in `app/src/test/java/app/recall/pods/`.
Use FILE blocks for new files and EDIT blocks for existing ones. Copy moved code character for character,
including comments. Never edit `ArchitectureTest.kt`.

## 1. Transcript parsing: `ai` → `feed`
- New file `feed/Transcripts.kt`, package `app.recall.pods.feed`: the whole `Transcripts` object with its KDoc and
  the import of `app.recall.pods.model.Segment`.
- New file `ai/Bm25.kt`, package `app.recall.pods.ai`: the whole `Bm25` object with its KDoc and the import of `kotlin.math.ln`.
- The reviewer deletes `ai/Transcripts.kt`. Don't write a block for it.
- `data/Sync.kt`: import `app.recall.pods.feed.Transcripts` instead of `app.recall.pods.ai.Transcripts`.
- `KaiFindingsTest.kt` and `TranscriptsTest.kt`: the same import change.

## 2. The loaded episode: `play` → `policy`
- New file `policy/PlaybackFiles.kt`, package `app.recall.pods.policy`: only the `PlaybackFiles` object with its KDoc.
- New file `play/PlaybackRules.kt`, package `app.recall.pods.play`: `mayLoadMedia` and `positionToSave` with their KDocs, still `internal`.
- The reviewer deletes `play/PlaybackFiles.kt`. Don't write a block for it.
- `data/MemorySaver.kt`, `data/Store.kt`, `ui/Player.kt`: import `app.recall.pods.policy.PlaybackFiles` instead of
  `app.recall.pods.play.PlaybackFiles`. Skip the import if the file already imports `app.recall.pods.policy.*`.
- `play/PlaybackService.kt`: add `import app.recall.pods.policy.PlaybackFiles`.

## 3. Support email check: `ai` → `policy`
- New file `policy/SupportEmail.kt`: `internal object SupportEmail` with `fun isValid(email: String): Boolean`, whose body is
  today's `AiReports.isValidEmail`.
- `ai/AiReport.kt`: `isValidEmail` keeps its name and visibility and only calls `SupportEmail.isValid(email)`. Add the import.
- `diag/AppLogs.kt`: `supportAddress()` uses `SupportEmail.isValid(it)`.

## 4. Model name in the log report: `diag` no longer asks `ai`
- `ai/ModelCatalog.kt`: add at file level
  `/** The model's name for a log report. An imported file's own name stays private. */`
  `internal fun logLabel(spec: ModelSpec): String`. It returns `"Imported model (LITERT_LM)"` when the id starts with `imported:`
  and `"<displayName> (<runtime.name>)"` otherwise. Take the text in brackets from `spec.runtime.name` in both cases.
- `diag/AppLogs.kt`: `install` gets a second parameter `activeModel: (Context) -> String` without a default. Save it in a
  `@Volatile private var` before anything else in `install` can fail. `deviceInfo` uses it for the text after
  `Active model: `. If it was never set, `deviceInfo` falls back to `basicDeviceInfo()`, as it does today for any error.
  Remove both `app.recall.pods.ai` imports.
- `RecallApp.kt`: `AppLogs.install(this) { logLabel(AiRuntime.activeSpec(it)) }`.

## 5. One new test
Add to `LogReviewTest.kt`: `an imported model never shows its file name in the log label`. Use `ModelSpec` as other tests do. An
imported spec with display name `My private model` gives exactly `Imported model (LITERT_LM)`. A built-in spec gives its display name and runtime.
