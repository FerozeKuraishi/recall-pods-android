import XCTest

@MainActor
final class AppShellUITests: XCTestCase {

    // MARK: - Helpers

    private func launch(_ mode: String, network: String = "wifi") -> XCUIApplication {
        let app = XCUIApplication()
        app.launchEnvironment["RECALL_SAMPLE_LIBRARY"] = mode
        app.launchEnvironment["RECALL_SAMPLE_NETWORK"] = network
        app.launch()
        return app
    }

    private func open(_ tab: String, in app: XCUIApplication) {
        let button = app.tabBars.buttons[tab]
        XCTAssertTrue(button.waitForExistence(timeout: 10), "Tab button '\(tab)' did not appear")
        tap(button, tab) { button.isSelected }
    }

    private func expect(_ text: String, in app: XCUIApplication) {
        XCTAssertTrue(app.staticTexts[text].firstMatch.waitForExistence(timeout: 5), "'\(text)' did not appear")
    }

    /// The line also shows the size, such as "Downloaded · 3 MB".
    private func expectDownloaded(in app: XCUIApplication) {
        let line = app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@", "Downloaded")).firstMatch
        XCTAssertTrue(line.waitForExistence(timeout: 10), "No episode was downloaded")
    }

    private func shot(_ name: String) {
        let screenshot = XCUIScreen.main.screenshot()
        let attachment = XCTAttachment(screenshot: screenshot)
        attachment.lifetime = .keepAlways
        attachment.name = name
        add(attachment)
    }

    private func follow(_ link: String, in app: XCUIApplication) {
        open("Add", in: app)
        let field = app.textFields["Feed link"]
        XCTAssertTrue(field.waitForExistence(timeout: 5), "'Feed link' text field did not appear")
        focus(field, "Feed link")
        field.typeText(link + "\n") // the keyboard can cover the button
    }

    /// Taps, and repeats the tap once if it had no effect. Every repeat is recorded, and CI allows one a run (IOS-TD-11).
    private func tap(_ element: XCUIElement, _ name: String, until worked: () -> Bool) {
        let outcome = tapOnceOrTwice(
            tap: { element.tap() },
            worked: {
                let end = Date().addingTimeInterval(5)
                repeat {
                    if worked() { return true }
                    Thread.sleep(forTimeInterval: 0.1)
                } while Date() < end
                return false
            },
            stillThere: { element.exists && element.isHittable }
        )
        if outcome == .workedOnRepeat || outcome == .ignoredTwice { shot("Ignored tap - \(name)") }
        XCTAssertNotEqual(outcome, .ignoredTwice, "Two taps on '\(name)' were ignored")
    }

    private func focus(_ field: XCUIElement, _ name: String) {
        tap(field, name) { field.value(forKey: "hasKeyboardFocus") as? Bool == true }
    }

    private func shows(_ text: String, in app: XCUIApplication) -> Bool {
        app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", text)).firstMatch.exists
    }

    /// `result`: what the tap makes appear. Without it, the button itself must go.
    private func tapButton(_ label: String, in app: XCUIApplication, shows result: String? = nil) {
        let button = app.buttons[label].firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 5), "Button '\(label)' did not appear")
        tap(button, label) { result.map { shows($0, in: app) } ?? !button.exists }
    }

    private func tapText(_ label: String, in app: XCUIApplication, shows result: String) {
        let text = app.staticTexts[label].firstMatch
        XCTAssertTrue(text.waitForExistence(timeout: 5), "'\(label)' did not appear")
        tap(text, label) { shows(result, in: app) }
    }

    private func chooseReason(_ label: String, in app: XCUIApplication) {
        let button = app.buttons[label].firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 5), "Reason '\(label)' did not appear")
        tap(button, label) { !shows("Choose a reason to see the report.", in: app) }
    }

    private func openAnswerSettings(in app: XCUIApplication) {
        let button = app.buttons["AI answers"].firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 5), "Button 'AI answers' did not appear")
        tap(button, "AI answers") { app.navigationBars.buttons["Search your episodes"].exists }
    }

    // MARK: - Tests

    func testEmptyLibraryExplainsWhereToStart() {
        continueAfterFailure = false
        let app = launch("fresh")

        open("Latest", in: app)
        expect("No episodes here yet", in: app)
        shot("Latest")

        tapButton("Find a podcast", in: app, shows: "Feed link")
        XCTAssertTrue(app.textFields["Feed link"].waitForExistence(timeout: 5), "'Feed link' text field did not appear after tapping 'Find a podcast'")

        open("Shows", in: app)
        expect("Your shelves start here", in: app)
        shot("Shows")

        open("Ask", in: app)
        expect("Nothing to search yet", in: app)
        shot("Ask")

        open("Storage", in: app)
        expect("Nothing stored yet", in: app)
        shot("Storage")
    }

    func testFollowedShowIsStillThereAfterRestart() {
        continueAfterFailure = false
        let app = launch("fresh")

        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)
        shot("Followed")

        open("Latest", in: app)
        expect("The estuary", in: app)
        expect("Ferries", in: app)
        expect("A long, slow bend through the water meadows", in: app)
        XCTAssertFalse(app.staticTexts["The spring"].exists, "'The spring' should not appear on Latest")
        shot("Latest with episodes")

        app.terminate()
        let app2 = launch("keep")

        open("Latest", in: app2)
        expect("The estuary", in: app2)

        open("Shows", in: app2)
        tapText("River Journal", in: app2, shows: "Unfollow")
        expect("The estuary", in: app2)
        shot("Show")
        app2.swipeUp() // the oldest episode is below the fold
        expect("The spring", in: app2)

        tapText("The spring", in: app2, shows: "Episode")
        let predicate = NSPredicate(format: "label CONTAINS %@", "Recorded on the river bank.")
        let matching = app2.staticTexts.matching(predicate)
        XCTAssertTrue(matching.firstMatch.waitForExistence(timeout: 5), "No static text containing 'Recorded on the river bank.' appeared")
        shot("Episode")
    }

    func testBadLinksAreExplained() {
        continueAfterFailure = false
        let app = launch("fresh")

        follow("river journal", in: app)
        expect("That isn't a feed link. Paste an address that starts with https://.", in: app)
        shot("Bad link")
    }

    func testUnfollowAsksFirst() {
        continueAfterFailure = false
        let app = launch("fresh")

        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)

        open("Latest", in: app)
        expectDownloaded(in: app)

        open("Shows", in: app)
        tapText("River Journal", in: app, shows: "Unfollow")
        let unfollow = app.buttons["Unfollow"].firstMatch
        XCTAssertTrue(unfollow.waitForExistence(timeout: 5), "'Unfollow' did not appear")
        tap(unfollow, "Unfollow") { shows("Unfollow River Journal", in: app) }
        let confirm = app.buttons["Unfollow River Journal"].firstMatch
        XCTAssertTrue(confirm.waitForExistence(timeout: 5), "Unfollow didn't ask first")
        shot("Unfollow")
        tap(confirm, "Unfollow River Journal") { !confirm.exists }
        expect("Your shelves start here", in: app)
    }

    func testDownloadsAreListedAndCanBeRemoved() {
        continueAfterFailure = false
        let app = launch("fresh")

        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)

        open("Latest", in: app)
        expectDownloaded(in: app)
        shot("Latest downloaded")

        open("Storage", in: app)
        expect("On this phone", in: app)
        expect("The estuary", in: app)
        shot("Storage with downloads")

        tapText("The estuary", in: app, shows: "Episode")
        tapButton("Remove download", in: app, shows: "Remove from this phone")
        XCTAssertTrue(app.buttons["Remove from this phone"].firstMatch.waitForExistence(timeout: 5), "Removing didn't ask first")
        Thread.sleep(forTimeInterval: 1) // the question is still opening
        shot("Remove download")
        tapButton("Remove from this phone", in: app)
        expect("Not downloaded", in: app)
        XCTAssertTrue(app.buttons["Download"].waitForExistence(timeout: 5), "'Download' button did not appear")
    }

    func testWaitsForWifiUntilMobileDataIsAllowed() {
        continueAfterFailure = false
        let app = launch("fresh", network: "cellular")

        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)

        open("Latest", in: app)
        expect("Waiting for Wi-Fi", in: app)
        shot("Waiting for Wi-Fi")

        open("Storage", in: app)
        let wifiOnly = app.switches["Unmetered Wi-Fi only"].firstMatch
        XCTAssertTrue(wifiOnly.waitForExistence(timeout: 5), "'Unmetered Wi-Fi only' switch did not appear")
        let toggle = wifiOnly.switches.firstMatch
        let before = wifiOnly.value as? String
        tap(toggle.exists ? toggle : wifiOnly, "Unmetered Wi-Fi only") { wifiOnly.value as? String != before }
        expect("On this phone", in: app)

        open("Latest", in: app)
        expectDownloaded(in: app)
    }

    func testAFailedDownloadIsExplained() {
        continueAfterFailure = false
        let app = launch("fresh")

        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)

        open("Shows", in: app)
        tapText("River Journal", in: app, shows: "Unfollow")
        app.swipeUp()
        let episode = app.staticTexts["Bridges and mills"].firstMatch
        XCTAssertTrue(episode.waitForExistence(timeout: 5), "'Bridges and mills' did not appear")
        tap(episode, "Bridges and mills") { shows("Episode", in: app) }
        expect("Not downloaded", in: app)
        tapButton("Download", in: app)
        expect("The audio is no longer at this address (HTTP 404).", in: app)
        shot("Failed download")
        XCTAssertTrue(app.buttons["Try again"].waitForExistence(timeout: 5), "'Try again' button did not appear")
    }

    func testAnEpisodePlaysAndRemembersItsPlace() {
        continueAfterFailure = false
        let app = launch("fresh")
        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)
        open("Latest", in: app)
        expectDownloaded(in: app)
        tapText("The estuary", in: app, shows: "Episode")
        tapButton("Play", in: app, shows: "Pause")
        XCTAssertTrue(app.buttons["Pause"].firstMatch.waitForExistence(timeout: 5), "'Pause' did not appear")
        shot("Playing")

        // The file is in use.
        tapButton("Remove download", in: app, shows: "Remove from this phone")
        tapButton("Remove from this phone", in: app)
        expect("Stop playback of this episode first.", in: app)

        tapButton("Now playing: The estuary", in: app, shows: "Stop playback")
        expect("6:15", in: app) // the real length, not the feed's 65 minutes
        let before = position(in: app)
        tap(app.buttons["Forward 30 seconds"].firstMatch, "Forward 30 seconds") { position(in: app) >= before + 30 }
        let reached = expectPosition(atLeast: before + 30, in: app)
        shot("Now Playing")
        tapButton("Stop playback", in: app)
        XCTAssertTrue(app.buttons["Now playing: The estuary"].waitForNonExistence(timeout: 5), "It is still loaded")

        app.terminate()
        let app2 = launch("keep")
        open("Latest", in: app2)
        tapText("The estuary", in: app2, shows: "Episode")
        tapButton("Play", in: app2, shows: "Pause")
        tapButton("Now playing: The estuary", in: app2, shows: "Stop playback")
        expectPosition(atLeast: reached, in: app2)
    }

    /// Seconds from the slider, which reads "1:10 of 6:15". The audio goes on while a slow Mac works, so tests can't expect an exact time.
    private func position(in app: XCUIApplication) -> Int {
        let slider = app.sliders["Position"].firstMatch
        XCTAssertTrue(slider.waitForExistence(timeout: 10), "The position did not appear")
        let time = (slider.value as? String ?? "").components(separatedBy: " of ")[0]
        return time.split(separator: ":").reduce(0) { $0 * 60 + (Int($1) ?? 0) }
    }

    @discardableResult
    private func expectPosition(atLeast seconds: Int, in app: XCUIApplication) -> Int {
        var now = position(in: app)
        for _ in 0..<10 where now < seconds {
            Thread.sleep(forTimeInterval: 0.5)
            now = position(in: app)
        }
        XCTAssertGreaterThanOrEqual(now, seconds, "The player is at the wrong place")
        return now
    }

    func testCleanupShowsWhatItRemovesAndAsksFirst() {
        continueAfterFailure = false
        let app = launch("fresh")
        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)
        open("Storage", in: app)
        expect("Nothing to clean up.", in: app)
        XCTAssertTrue(app.staticTexts["3 episodes · 9 MB"].waitForExistence(timeout: 15), "The three downloads did not finish")

        // Keeping only the newest episode makes the other two candidates. Protect one of them.
        open("Latest", in: app)
        tapText("Ferries", in: app, shows: "Episode")
        tapButton("Protect from cleanup", in: app, shows: "Stop protecting")
        XCTAssertTrue(app.buttons["Stop protecting"].waitForExistence(timeout: 5), "It wasn't protected")
        open("Shows", in: app)
        tapText("River Journal", in: app, shows: "Unfollow")
        let picker = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "In Latest")).firstMatch
        XCTAssertTrue(picker.waitForExistence(timeout: 5), "The episode count did not appear")
        tap(picker, "In Latest") { shows("Newest episode", in: app) }
        tapButton("Newest episode", in: app)

        open("Storage", in: app)
        expect("Nothing is removed until you approve it.", in: app)
        expect("3 episodes · 9 MB", in: app) // changing the count removed nothing
        shot("Storage with cleanup")
        let review = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Review 1 download")).firstMatch // the label also reads the size
        XCTAssertTrue(review.waitForExistence(timeout: 5), "The review button did not appear")
        tap(review, "Review 1 download") { shows("Remove 1", in: app) }
        XCTAssertTrue(app.buttons["Remove 1"].waitForExistence(timeout: 5), "The review did not open")
        Thread.sleep(forTimeInterval: 1) // the sheet is still opening
        shot("Review cleanup")
        tapButton("Remove 1", in: app, shows: "Removed 1 download.")
        expect("Removed 1 download.", in: app)
        expect("2 episodes · 6 MB", in: app)

        tapButton("Cleanup rules", in: app, shows: "Off: you review what is removed.")
        expect("Off: you review what is removed.", in: app)
        shot("Cleanup rules")
        let automatic = app.switches["Clean up automatically"].firstMatch
        XCTAssertTrue(automatic.waitForExistence(timeout: 5), "The automatic switch did not appear")
        let toggle = automatic.switches.firstMatch
        tap(toggle.exists ? toggle : automatic, "Clean up automatically") { shows("Turn on", in: app) }
        XCTAssertTrue(app.buttons["Turn on"].waitForExistence(timeout: 5), "It was turned on without asking")
    }

    func testASearchFindsTheTranscriptAndPlaysFromThere() {
        continueAfterFailure = false
        let app = launch("fresh")
        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)
        open("Ask", in: app)
        let scope = "Looks through the transcripts and show notes of 3 episodes on this phone. Nothing is sent."
        XCTAssertTrue(app.staticTexts[scope].waitForExistence(timeout: 20), "The three episodes did not become searchable")

        let field = app.textFields["Words to find"]
        XCTAssertTrue(field.waitForExistence(timeout: 5), "The search field did not appear")
        focus(field, "Words to find")
        field.typeText("kingfisher post\n")
        expect("Best matches", in: app)
        let source = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", "River Journal · Transcript")).firstMatch
        XCTAssertTrue(source.waitForExistence(timeout: 5), "The result doesn't say that it is from the transcript")
        shot("Search results")
        tapButton("Play from 0:12", in: app, shows: "Now playing: The estuary")
        tapButton("Now playing: The estuary", in: app, shows: "Stop playback")
        expectPosition(atLeast: 12, in: app)
        tapButton("Stop playback", in: app)
        XCTAssertTrue(app.buttons["Now playing: The estuary"].waitForNonExistence(timeout: 5), "It is still loaded")

        focus(field, "Words to find")
        field.typeText(" zebra\n") // more words still find the same passage
        expect("Best matches", in: app)
        focus(field, "Words to find")
        field.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: 30) + "zebra\n")
        expect("No match. Try other words: only exact words are found.", in: app)
        shot("No match")
    }

    func testAShowIsFoundByNameAndFollowed() {
        continueAfterFailure = false
        let app = launch("fresh")
        open("Add", in: app)
        expect("Searches Apple's podcast directory. Apple receives your words when you tap Search. This can use mobile data.", in: app)
        let field = app.textFields["Podcast name"]
        XCTAssertTrue(field.waitForExistence(timeout: 5), "The name field did not appear")
        focus(field, "Podcast name")
        field.typeText("river\n")
        expect("Shows found", in: app)
        expect("Example Radio", in: app)
        shot("Shows found")
        tapButton("Follow River Journal", in: app, shows: "Following River Journal.")
        expect("Following River Journal.", in: app)
        XCTAssertTrue(app.buttons["Follow River Journal"].waitForNonExistence(timeout: 5), "It can be followed twice")
        XCTAssertTrue(app.buttons["Follow Rivers at Night"].exists, "The other show is gone")

        focus(field, "Podcast name")
        field.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: 10) + "https://feeds.example/private\n")
        expect("That is a link, so it wasn't sent. Paste it under Feed link.", in: app)
        focus(field, "Podcast name")
        field.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: 40) + "zebra\n")
        expect("No open feed found. Some shows are exclusive to one app. Try another name, or paste the feed link.", in: app)

        open("Shows", in: app)
        expect("River Journal", in: app)
    }

    func testAServerIsConnectedAndWritesAnAnswer() {
        continueAfterFailure = false
        let app = launch("fresh")
        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)
        open("Ask", in: app)
        XCTAssertTrue(app.staticTexts["Looks through the transcripts and show notes of 3 episodes on this phone. Nothing is sent."].waitForExistence(timeout: 20))
        let field = app.textFields["Words to find"]
        focus(field, "Words to find")
        field.typeText("kingfisher post\n")
        expect("Best matches", in: app)
        XCTAssertFalse(app.buttons["Write an answer"].exists, "AI must be off at first")

        openAnswerSettings(in: app)
        expect("AI answers are off", in: app)
        let address = app.textFields["Server address"]
        XCTAssertTrue(address.waitForExistence(timeout: 5), "The address field did not appear")
        focus(address, "Server address")
        address.typeText("http://answers.example\n")
        app.secureTextFields["Server key"].typeText("\n")
        expect("The address must start with https://. This app doesn't send your questions over an open connection.", in: app)
        focus(address, "Server address")
        address.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: 30) + "answers.example\n")
        app.secureTextFields["Server key"].typeText("sample\n")
        expect("Choose a model", in: app)
        shot("Choose a model")
        tapButton("Use river-small", in: app, shows: "Turn off AI answers")
        XCTAssertTrue(app.buttons["Turn off AI answers"].waitForExistence(timeout: 5), "The server was not saved")
        shot("AI answers on")
        let back = app.navigationBars.buttons["Search your episodes"]
        tap(back, "Back to search") { !back.exists }

        tapButton("Write an answer", in: app)
        expect("The kingfisher waits on the old ferry post until the tide turns [1].", in: app)
        expect("Written by AI from the numbered passages below. It can be wrong, so check them.", in: app)
        shot("Answer")

        focus(field, "Words to find")
        field.typeText(" slowly\n")
        tapButton("Write an answer", in: app)
        tapButton("Stop", in: app)
        expect("Stopped. Nothing was kept.", in: app)

        // The key and the choice are still there after a restart.
        app.terminate()
        let again = launch("keep")
        open("Ask", in: again)
        openAnswerSettings(in: again)
        tapButton("Turn off AI answers", in: again, shows: "AI answers are off")
        expect("AI answers are off", in: again)
    }

    func testAnEpisodeIsSummarizedByTheServer() {
        continueAfterFailure = false
        let app = launch("fresh")
        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)
        open("Latest", in: app)
        expectDownloaded(in: app)
        tapText("The estuary", in: app, shows: "Episode")
        XCTAssertTrue(app.buttons["Protect from cleanup"].waitForExistence(timeout: 5), "The episode did not open")
        XCTAssertFalse(app.buttons["Write a summary"].exists, "AI must be off at first")

        open("Ask", in: app)
        openAnswerSettings(in: app)
        let address = app.textFields["Server address"]
        XCTAssertTrue(address.waitForExistence(timeout: 5), "The address field did not appear")
        focus(address, "Server address")
        address.typeText("answers.example\n")
        app.secureTextFields["Server key"].typeText("sample\n")
        expect("Choose a model", in: app)
        shot("What the server receives")
        tapButton("Use river-small", in: app, shows: "Turn off AI answers")
        XCTAssertTrue(app.buttons["Turn off AI answers"].waitForExistence(timeout: 5), "The server was not saved")

        open("Latest", in: app)
        expect("Sends this episode's title and transcript to answers.example.", in: app)
        shot("Before a summary")
        tapButton("Write a summary", in: app)
        expect("At the estuary, a kingfisher waits for the tide.", in: app)
        expect("Written by AI. It can be wrong.", in: app)
        XCTAssertTrue(app.buttons["Write it again"].waitForExistence(timeout: 5), "The summary did not finish")
        shot("Summary")

        tap(app.navigationBars.buttons.element(boundBy: 0), "Back to Latest") { shows("A long, slow bend through the water meadows", in: app) }
        tapText("A long, slow bend through the water meadows", in: app, shows: "Episode")
        expect("Sends this episode's title and show notes to answers.example. It has no transcript.", in: app)
        tapButton("Write a summary", in: app)
        tapButton("Stop", in: app)
        expect("Stopped. Nothing was saved.", in: app)

        // The summary outlives a restart and turning AI off.
        app.terminate()
        let again = launch("keep")
        open("Latest", in: again)
        tapText("The estuary", in: again, shows: "Episode")
        expect("At the estuary, a kingfisher waits for the tide.", in: again)
        open("Ask", in: again)
        openAnswerSettings(in: again)
        tapButton("Turn off AI answers", in: again, shows: "AI answers are off")
        expect("AI answers are off", in: again)
        open("Latest", in: again)
        expect("At the estuary, a kingfisher waits for the tide.", in: again)
        XCTAssertFalse(again.buttons["Write it again"].exists, "AI is off")
    }

    func testTheLibraryIsReviewedAndExported() {
        continueAfterFailure = false
        let app = launch("fresh")
        open("Storage", in: app)
        expect("Nothing stored yet", in: app)
        XCTAssertFalse(app.buttons["Export library"].exists, "There is nothing to export yet")
        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)
        follow("https://feeds.example/lake?key=sample", in: app)
        expect("Following Lake Letters.", in: app)

        open("Storage", in: app)
        app.swipeUp()
        tapButton("Export library", in: app, shows: "Choose what to export")
        let river = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "River Journal")).firstMatch
        let lake = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Lake Letters")).firstMatch
        XCTAssertTrue(river.waitForExistence(timeout: 5), "The shows did not appear")
        XCTAssertTrue(river.isSelected, "A public show is ticked at first")
        XCTAssertFalse(lake.isSelected, "A show that may be private must not be ticked")
        XCTAssertTrue(lake.label.contains("may be private"), "The reason is missing")
        shot("Export review")

        // Closing the system's file screen saves nothing.
        tapButton("Save file", in: app, shows: "Save")
        shot("Choose a place")
        // It has no Cancel button. It closes by pulling it down.
        let top = app.buttons["Save"].firstMatch.coordinate(withNormalizedOffset: CGVector(dx: -1.5, dy: 0.5))
        top.press(forDuration: 0.1, thenDragTo: top.withOffset(CGVector(dx: 0, dy: 700)))
        XCTAssertTrue(app.buttons["Save"].firstMatch.waitForNonExistence(timeout: 5), "The file screen is still open")
        XCTAssertTrue(app.buttons["Save file"].isHittable, "The review is gone")
        XCTAssertTrue(river.isSelected, "The choice is lost")
        XCTAssertFalse(app.staticTexts["Saved 1 show to a file."].exists, "Nothing was saved")

        tapButton("Save file", in: app, shows: "Save")
        tapButton("Save", in: app)
        expect("Saved 1 show to a file.", in: app)
        shot("Exported")
    }

    func testABadSummaryAndAnswerCanBeReported() {
        continueAfterFailure = false
        let app = launch("fresh")
        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)
        open("Latest", in: app)
        expectDownloaded(in: app)
        open("Ask", in: app)
        openAnswerSettings(in: app)
        let address = app.textFields["Server address"]
        XCTAssertTrue(address.waitForExistence(timeout: 5), "The address field did not appear")
        focus(address, "Server address")
        address.typeText("answers.example\n")
        app.secureTextFields["Server key"].typeText("sample\n")
        tapButton("Use river-small", in: app, shows: "Turn off AI answers")
        XCTAssertTrue(app.buttons["Turn off AI answers"].waitForExistence(timeout: 5), "The server was not saved")
        let back = app.navigationBars.buttons["Search your episodes"]
        tap(back, "Back to search") { !back.exists }

        // An answer: a reason, a note, the whole report, then a copy.
        let field = app.textFields["Words to find"]
        focus(field, "Words to find")
        field.typeText("kingfisher post\n")
        tapButton("Write an answer", in: app)
        tapButton("Report this answer", in: app, shows: "Choose a reason to see the report.")
        expect("Choose a reason to see the report.", in: app)
        XCTAssertFalse(app.buttons["Copy report"].exists, "There is nothing to copy yet")
        chooseReason("Wrong or misleading", in: app)
        let note = app.descendants(matching: .any)["Anything else? (optional)"].firstMatch
        XCTAssertTrue(note.waitForExistence(timeout: 5), "The note field did not appear")
        tap(note, "Anything else?") { app.keyboards.firstMatch.exists }
        note.typeText("It was a heron")
        shot("Report reasons")
        app.swipeUp()
        let start = "Type: answer\nReason: Wrong or misleading (INACCURATE)\nModel: river-small\nApp version: "
        let whole = app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@ AND label CONTAINS %@ AND label ENDSWITH %@", start,
            "\n\nNote:\nIt was a heron\n\nAI response:\n", "The kingfisher waits on the old ferry post until the tide turns [1].")).firstMatch
        XCTAssertTrue(whole.waitForExistence(timeout: 5), "The report is not shown in full")
        XCTAssertFalse(whole.label.contains("kingfisher post"), "The question must not be in the report")
        shot("Report")
        app.swipeUp()
        tapButton("Copy report", in: app, shows: "Copied. Nothing is sent until you send it yourself.")
        expect("Copied. Nothing is sent until you send it yourself.", in: app)
        // A simulator has no email app.
        tapButton("Email report", in: app, shows: "No email app opened. Share or copy the report instead.")
        expect("No email app opened. Share or copy the report instead.", in: app)
        shot("Report without an email app")
        tapButton("Close", in: app)
        XCTAssertTrue(app.buttons["Report this answer"].waitForExistence(timeout: 5), "The answer is gone")

        // A saved summary, also with AI off.
        open("Latest", in: app)
        tapText("The estuary", in: app, shows: "Episode")
        tapButton("Write a summary", in: app)
        XCTAssertTrue(app.buttons["Report this summary"].waitForExistence(timeout: 10), "The summary can't be reported")
        XCTAssertTrue(app.buttons["Write it again"].waitForExistence(timeout: 5), "The summary did not finish")
        XCTAssertGreaterThanOrEqual(app.buttons["Report this summary"].frame.height, app.buttons["Write it again"].frame.height, "It is harder to tap than the button below it")
        expect("Show notes", in: app)
        shot("Summary with a report button")
        open("Ask", in: app)
        openAnswerSettings(in: app)
        tapButton("Turn off AI answers", in: app, shows: "AI answers are off")
        open("Latest", in: app)
        tapButton("Report this summary", in: app, shows: "Choose a reason to see the report.")
        chooseReason("Something else", in: app)
        app.swipeUp()
        let summary = app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@", "Type: summary\nReason: Something else (OTHER)\nModel: river-small\n")).firstMatch
        XCTAssertTrue(summary.waitForExistence(timeout: 5), "The report must name the model that wrote the summary")
    }
}
