# IOS-05A, step 2 · Swift reads the shared feeds

Create one file: `ios/RecallLibrary/Tests/RecallLibraryTests/FeedContractTests.swift`. Return it as a complete FILE block. Don't change any other file.
Follow the style of `RetentionContractTests.swift` below, including how it finds the repository root. The folder depth is the same.

- `import XCTest`, `import Foundation`, `@testable import RecallLibrary`. Class `FeedContractTests: XCTestCase`.
- `testSwiftReadsEverySharedFeed()`: decode `contracts/v1/feed.json`. Check `rule` is `parseFeed`, `version` is 1, there is at least one case and IDs are unique.
  Each case has `id`, `xml`, optional `rejected` and optional `expected`. Use private `Decodable` types and map them to `ParsedFeed` and `ParsedEpisode`.
  - `rejected == true`: `FeedParser.parse(Data(xml.utf8))` must throw.
  - otherwise `expected` must be present. Compare the whole `ParsedFeed`. A throw is a failure for that case only, and the loop continues.
  - Every message starts with the case ID.
- `testOddDurationsNeverCrash()`: for each of `"1e30"`, `"nan"`, `"inf"`, `"-5"`, `"99999999999999999999:00:00"` parse this feed with the text put in the duration, and expect one episode with `durationS == 0`:
  `<rss xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"><channel><title>T</title><item><enclosure url="https://feeds.example/a.mp3"/><itunes:duration>HERE</itunes:duration></item></channel></rss>`
- `testLargeFeedIsQuick()`: build a feed with 3,000 items, each with a title, guid, enclosure and `<pubDate>Tue, 01 Sep 2026 10:00:00 +0000</pubDate>`. Parse it. Expect 3,000 episodes, all with `pubTs == 1788256800000`, in under 10 seconds measured with `Date()`.
