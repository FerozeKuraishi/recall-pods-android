# IOS-05D, step 1 · Tests for the follow model

Create one file: `ios/RecallLibrary/Tests/RecallLibraryTests/LibraryModelTests.swift`. Return it as a complete FILE block. Don't change any other file.
`LibraryModel.swift` below is a stub, so every test must fail for now. The tests must never crash on empty results: use `XCTUnwrap` or `first`, not `[0]`, and no `try!`.

Setup
- `import Foundation`, `import RecallRules`, `import XCTest`, `@testable import RecallLibrary`. `@MainActor final class LibraryModelTests: XCTestCase`.
- A private `actor FakeReader: FeedReading` with `var answers: [String: Result<ParsedFeed, FeedError>]` keyed by `address.text`, a `func set(_:_:)`, and `private(set) var reads: [String]`. No answer means `throw FeedError.unreachable`.
- A private helper that makes a store in a new unique temporary folder and returns the model, store and reader. `now` returns 1000. Give each test its own folder.
  XCTest's `setUp` is not on the main actor, so make the folder in the helper, and remove it with `addTeardownBlock`.
- A private helper `feed(_ title: String, _ count: Int) -> ParsedFeed` with episodes `g0...`, titles `Episode 0...`, `pubTs` = index, and an `https://a.example/<index>.mp3` audio address.

Tests. Compare message text exactly.
1. `testFollowSavesTheShowAndSaysSo`: follow `" http://feeds.example/river "` with a feed titled "River Journal" and 5 episodes at `https://feeds.example/river`. The returned show has `feedUrl` `https://feeds.example/river` and `keepLatest` 3. `shows` has one show. `latest` titles are Episode 4, 3, 2. Message `Following River Journal.`, not an error. `isBusy` is false. A second model on the same store has the same `shows` and `latest` after `load()`.
2. `testFollowingAgainSaysAlreadyFollowing`: following the same link twice gives message `You already follow River Journal.` and one show. The feed is read only once.
3. `testFollowErrorsAreExplained`: for each pair, follow returns nil, `shows` stays empty and `message` is an error with exactly this text:
   - text `river journal` → `That isn't a feed link. Paste an address that starts with https://.`
   - text `https://me:pw@feeds.example/a` → `Links that contain a user name or password aren't supported yet.`
   - `.status(404)` → `The feed is no longer at this address (HTTP 404).`
   - `.status(403)` → `The server refused access (HTTP 403).`
   - `.status(500)` → `The server answered with an error (HTTP 500).`
   - `.tooLarge` → `This feed is too large to load.`
   - `.redirectRefused` → `This link leads to an address that isn't secure, so it wasn't opened.`
   - `.unreachable` → `Could not reach the server over a secure connection. Check your connection and the link.`
   - `.notAFeed` → `This link isn't a podcast feed.`
4. `testRefreshAddsNewEpisodesAndReportsFailures`: follow "A" (2 episodes) and "B" (1 episode). Change A's answer to 4 episodes and B's to `.unreachable`. After `refreshAll()`, A has 4 episodes and B still has 1. The message is an error: `2 new episodes. 1 show couldn't be checked.` Then fix B and refresh again: `No new episodes.`, not an error. Then add one episode to A: `1 new episode.`
5. `testRefreshWithNoShowsDoesNothing`: message stays nil and the reader is never used.
6. `testChangingTheCountUpdatesLatest`: after following 5 episodes, set 1 → `latest` has only Episode 4 and `shows.first?.keepLatest` is 1. Set `Retention.allEpisodes` → 5 episodes. The reader is not used again.
7. `testUnfollowRemovesEverything`: returns true, `shows` and `latest` are empty, message `Unfollowed River Journal.`
8. `testUnfollowWithADownloadIsRefused`: `try await store.execute("UPDATE episodes SET audio_key='x'")`, then unfollow returns false, the show is still in `shows`, and the message is the error `Remove this show's downloads first.`
