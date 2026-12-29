# IOS-10A · The export file and its address check

Replace `ios/RecallLibrary/Sources/RecallLibrary/LibrarySnapshot.swift` with one complete FILE block. It holds stubs now. Keep every name, signature and comment. Import only `Foundation`. Swift 6 mode, must also build on Linux. The tests in `LibrarySnapshotTests.swift` must pass. Don't change them.

## `LibrarySnapshot.json()`
- UTF-8 JSON of exactly this shape. Every key is always written, with `null` for a nil value. Use a private `Encodable` or custom `encode(to:)`: Swift's generated code leaves nil out, so it is not enough.
- Top level: `format` = `"recall-pods-library"`, `version` = 1, `settings`, `shows`.
- `settings`: `wifiOnly`, `cleanupEnabled`, `playedAfterDays`, `deletePlayed`, `deleteOutsideLatest`, `downloadedBeforeDays` (number or null), `deleteUnfinished`.
- A show: `feed`, `title`, `keepLatest`, `autoDelete`, `episodes`.
- An episode: `guid`, `title`, `positionMs` (decimal string), `played`, `playedAtMs` (decimal string or null), `kept`, `autoDownloadBlocked`, `summary`, `summaryModel` (string or null).
- Shows are sorted by `feed`, episodes by `guid`, both by their UTF-8 bytes, not by Swift's `<` on `String`.
- `JSONEncoder` with `.prettyPrinted`, `.sortedKeys` and `.withoutEscapingSlashes`.

## `ExportCheck.of(_ address:)`
Work on `URLComponents(string:)`. Text without a scheme, or that can't be read as an address, is `.ready`.
1. A user or a password, also an empty one: `.hasPassword`.
2. A query that isn't empty: `.mayBePrivate`.
3. For each part of the path between slashes: `.mayBePrivate` when it holds 16 or more ASCII letters and digits in a row, with at least one letter and one digit among them, or when the part without its hyphens is only hex digits, 16 or more.
4. Otherwise `.ready`.
