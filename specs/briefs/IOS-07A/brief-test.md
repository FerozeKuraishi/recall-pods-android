# IOS-07A, step 1 · Tests for the playback rules

Create one file: `ios/RecallRules/Tests/RecallRulesTests/PlaybackRuleTests.swift`. Return it as a complete FILE block. Don't change any other file.
`Playback.swift` below is a stub, so the tests compile and fail. Only `import XCTest` and `@testable import RecallRules`. No labels or arguments other than those in the stub.

`final class PlaybackRuleTests: XCTestCase` with these tests. All times are Int64 milliseconds.
1. `testTheStoppingPlaceIsSaved`: `PlaybackRule.positionToSave(84_999, durationMs: 90_000, ended: false)` is 84_999. 85_000 of 90_000 is 0. 85_000 with duration nil is 85_000. 85_000 with duration 0 is 85_000. -1 of 90_000 is 0. 10_000 of 90_000 with `ended: true` is 0. 10_000 with duration nil and `ended: true` is 0. `Int64.max` with duration nil is `Int64.max`.
2. `testStartingUsesTheRealLength`: `PlaybackRule.start(savedMs: 12_000, durationMs: 90_000)` is 12_000. 90_000 of 90_000 is 0. 95_000 of 90_000 is 0. 95_000 with duration nil is 95_000. -5 of 90_000 is 0.
3. `testSkippingStaysInsideTheEpisode`: `PlaybackRule.seek(to: 100_000, durationMs: 90_000)` is 90_000. -15_000 is 0. 100_000 with duration nil is 100_000. 100_000 with duration 0 is 100_000. 30_000 of 90_000 is 30_000.
4. `testTheFileTypeComesFromTheFirstBytes`: `AudioFileType.mime(of:)` takes `[UInt8]`.
   "ID3" followed by zeros → `audio/mpeg`. `[0xFF, 0xFB, 0x90, 0x00]` and `[0xFF, 0xF3, 0, 0]` → `audio/mpeg`. `[0xFF, 0xF1, 0, 0]` and `[0xFF, 0xF9, 0, 0]` → `audio/aac`.
   Four zero bytes then "ftypM4A " → `audio/mp4`. "RIFF", four zero bytes, "WAVE" → `audio/wav`. "fLaC" → `audio/flac`.
   Unknown gives nil: `[]`, `[0xFF]`, "<htm", "RIFF" alone, `[0xFF, 0x00, 0, 0]`. Build text with `Array("ID3".utf8)`.
