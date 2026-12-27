# IOS-08A · Transcripts and ranking

Replace two files with complete FILE blocks: `ios/RecallLibrary/Sources/RecallLibrary/Transcripts.swift` and `ios/RecallLibrary/Sources/RecallLibrary/Bm25.swift`. They are stubs now. Keep every name, signature and comment. `import Foundation` only. Swift 6 mode, must also build on Linux.
`Transcripts.kt` and `Bm25.kt` are the Android rules. Give the same results for the shared cases.

## Traps between Kotlin and Swift
- Kotlin lengths are UTF-16 units. Swift `count` is not. Measure with `.utf16.count`. Keep a running length instead of measuring the growing text again.
- `"\r\n"` is one Swift `Character`, and `"e\u{301}"` is one too. Split and compare `unicodeScalars`, or use `replacingOccurrences`, never `Character` checks for these.
- Digits are only `0`–`9`. In a regular expression write `[0-9]`, not `\d`.
- `NSRegularExpression` may be a `static let`. A Swift `Regex` may not, because it isn't Sendable.
- `sort` doesn't promise to keep equal elements in order. Break ties by position.

## `Transcripts.swift`
- `parse` as in Kotlin. A cue without text is skipped, and so is a block without a time line.
- `chunk` as in Kotlin, except that a long segment is never cut inside a surrogate pair: when unit `target` would fall between the two halves, cut one unit earlier.

## `Bm25.swift`
- `tokens`: lowercase, runs of `a`–`z`, `0`–`9` and `'`, at least 2 long, not in the stop list. Same stop list as Kotlin.
- `Scorer`: same formula, k1 1.2 and b 0.75. Keep only counts of matching texts. `top` returns the best IDs, ties in the order they were added.
- `add` must be fast: tokenize the UTF-8 bytes in place when all are below 0x80, otherwise use `tokens`. Both ways must agree.
