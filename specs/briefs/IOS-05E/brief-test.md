# IOS-05E, step 1 · App tests for following a feed

Return complete FILE blocks for exactly two files: `ios/RecallPodsTests/AppShellTests.swift` and `ios/RecallPodsUITests/AppShellUITests.swift`. Don't change any other file.

## `AppShellTests.swift`
Keep all four existing tests unchanged. Add `import RecallLibrary` and `testAddTabExplainsFeedLinks`:
`AppTab.add.emptyTitle` is `Follow a podcast` and `AppTab.add.emptyMessage` is `Paste the address of its RSS feed. Searching by name isn't ready yet.`

## `AppShellUITests.swift`
Replace the two tests. Keep the class name, `@MainActor` and `continueAfterFailure = false` at the start of each test.
The app takes a launch environment variable `RECALL_SAMPLE_LIBRARY`: `fresh` starts with an empty sample library, `keep` opens the one the last launch left. The sample feed is
`https://feeds.example/river`, "River Journal", with these episodes, newest first: "The estuary", "Ferries", "A long, slow bend through the water meadows", "Bridges and mills", "The spring".

Private helpers in the class:
- `launch(_ mode: String) -> XCUIApplication`: sets the variable and launches.
- `open(_ tab: String, in app: XCUIApplication)`: waits up to 10 s for `app.tabBars.buttons[tab]`, asserts and taps.
- `expect(_ text: String, in app: XCUIApplication)`: `app.staticTexts[text].firstMatch.waitForExistence(timeout: 5)`, asserts with the text in the message.
- `shot(_ name: String)`: the screenshot attachment code from the current file, `lifetime = .keepAlways`.
- `follow(_ link: String, in app: XCUIApplication)`: opens Add, taps `app.textFields["Feed link"]`, types the link, taps `app.buttons["Follow"]`.

Tests:
1. `testEmptyLibraryExplainsWhereToStart`: launch fresh. Latest shows "No episodes here yet". Tap `app.buttons["Find a podcast"]`, then `app.textFields["Feed link"]` exists.
   Open Shows, Ask and Storage and expect "Your shelves start here", "Ask isn't ready yet" and "Nothing stored yet". Take a screenshot of each tab named after it.
2. `testFollowedShowIsStillThereAfterRestart`: launch fresh, follow the sample feed, expect "Following River Journal.", shot "Followed". Open Latest and expect the three newest titles, and assert `app.staticTexts["The spring"]` doesn't exist. Shot "Latest with episodes".
   `app.terminate()`, launch keep. Expect "The estuary" on Latest without following again.
   Open Shows, tap `app.staticTexts["River Journal"].firstMatch`, expect "The spring", shot "Show". Tap `app.staticTexts["The spring"].firstMatch`. Expect `app.staticTexts` containing "Recorded on the river bank." (use an `NSPredicate(format: "label CONTAINS %@", ...)` with `containing(_:)`). Shot "Episode".
3. `testBadLinksAreExplained`: launch fresh. Follow `river journal` and expect "That isn't a feed link. Paste an address that starts with https://.". Shot "Bad link".
4. `testUnfollowAsksFirst`: launch fresh, follow the sample feed, expect "Following River Journal.". Open Shows, tap the show, tap `app.buttons["Unfollow"].firstMatch`, expect the button `Unfollow River Journal` to appear, shot "Unfollow", tap it, and expect "Your shelves start here".
