# IOS-03A, step 1 · Tests for the iPhone app shell

Write exactly two new files. Don't change any other file. Swift 6 language mode, XCTest, iOS 17. The current app sources are shown below.
They are stubs, so these tests must compile and FAIL on their assertions. No force unwraps, skips or sleeps.

## `ios/RecallPodsTests/AppShellTests.swift`
Imports `XCTest`, `RecallRules` and `@testable import RecallPods`. Class `AppShellTests: XCTestCase`.
1. `testTabsMatchAndroidInOrder`: the titles of `AppTab.allCases` equal `["Latest", "Shows", "Add", "Ask", "Storage"]`.
2. `testEveryTabHasSymbolAndEmptyText`: for each tab, `symbol`, `emptyTitle` and `emptyMessage` are not empty. Use the tab in the failure message.
3. `testDefaultRulesKeepThreeNewestAndProtectTheLoadedEpisode`: call `LibraryRules.plan(for:loadedEpisode:now:)` with six episodes,
   IDs 1 to 6 with `pubTs` equal to the ID. 1, 2 and 3 are downloaded. 4, 5 and 6 are not. None is played or kept, and `playedAt` is nil.
   `loadedEpisode` is 2 and `now` is 8_640_000_000. Expect `download == [6, 5, 4]` and `delete == [1, 3]`.
4. `testPlayedEpisodeIsDeletedOnlyAfterADay`: `now` is 8_640_000_000. Episode 1 was played at 8_553_600_000 and episode 2 at 8_553_600_001.
   Both are downloaded and played, `pubTs` equals the ID, nothing is loaded. Expect `download == []` and `delete == [1]`.

## `ios/RecallPodsUITests/AppShellUITests.swift`
Imports `XCTest` only. Mark the class `@MainActor final class AppShellUITests: XCTestCase`. Set `continueAfterFailure = false` at the start of each test, not in `setUp`.
1. `testEveryTabOpensItsScreen`: launch `XCUIApplication()`. For each of the pairs below, find `app.tabBars.buttons[title]`,
   assert `waitForExistence(timeout: 10)`, tap it, then assert that `app.staticTexts[emptyTitle]` exists within 5 seconds.
   After each one, attach `XCUIScreen.main.screenshot()` as an `XCTAttachment` with `lifetime = .keepAlways` and `name` set to the tab title.
   Pairs: Latest / No episodes here yet, Shows / Your shelves start here, Add / Adding shows isn't ready yet, Ask / Ask isn't ready yet, Storage / Nothing stored yet.
2. `testFindAPodcastOpensAdd`: launch, tap `app.buttons["Find a podcast"]` on the first screen after it exists, then assert that
   `app.staticTexts["Adding shows isn't ready yet"]` exists within 5 seconds.
