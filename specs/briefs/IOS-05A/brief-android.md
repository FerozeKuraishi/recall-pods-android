# IOS-05A, step 1 · Android reads the shared feeds

Create one file: `app/src/test/java/app/recall/pods/FeedContractTest.kt`. Return it as a complete FILE block. Don't change any other file.
It checks the existing `FeedParser` against `contracts/v1/feed.json`, in the style of `RetentionContractTest.kt` below.

- Class `FeedContractTest`, package `app.recall.pods`, JUnit 4, one test: `androidReadsEverySharedFeed`.
- Read `File("../contracts/v1/feed.json")`. Check `rule` is `parseFeed`, `version` is 1, there is at least one case, and case IDs are unique.
- For a case with `"rejected": true`, `FeedParser.parse(xml)` must throw an `Exception`. Not throwing is a failure.
- For every other case build a `ParsedFeed` from `expected` and compare the whole value with `FeedParser.parse(xml)`.
  `artUrl` and `transcriptUrl` are JSON null when absent: use `isNull(name)`. `optString` would turn null into text.
  Read `pubTs` with `getLong` and `durationS` with `getInt`. Every other field is required, so use `get...`, not `opt...`.
- `JSONArray` has no `toList()` or iterator here. Loop over indices.
- Collect all failures, including an unexpected exception from one case, and fail once at the end. Start each message with the case ID.
