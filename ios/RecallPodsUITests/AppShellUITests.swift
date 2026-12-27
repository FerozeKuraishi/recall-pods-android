import XCTest

@MainActor
final class AppShellUITests: XCTestCase {

    // MARK: - Helpers

    private func launch(_ mode: String) -> XCUIApplication {
        let app = XCUIApplication()
        app.launchEnvironment["RECALL_SAMPLE_LIBRARY"] = mode
        app.launch()
        return app
    }

    private func open(_ tab: String, in app: XCUIApplication) {
        let button = app.tabBars.buttons[tab]
        XCTAssertTrue(button.waitForExistence(timeout: 10), "Tab button '\(tab)' did not appear")
        button.tap()
    }

    private func expect(_ text: String, in app: XCUIApplication) {
        XCTAssertTrue(app.staticTexts[text].firstMatch.waitForExistence(timeout: 5), "'\(text)' did not appear")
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
        field.tap()
        field.typeText(link)
        app.buttons["Follow"].tap()
    }

    // MARK: - Tests

    func testEmptyLibraryExplainsWhereToStart() {
        continueAfterFailure = false
        let app = launch("fresh")

        open("Latest", in: app)
        expect("No episodes here yet", in: app)
        shot("Latest")

        app.buttons["Find a podcast"].tap()
        XCTAssertTrue(app.textFields["Feed link"].waitForExistence(timeout: 5), "'Feed link' text field did not appear after tapping 'Find a podcast'")

        open("Shows", in: app)
        expect("Your shelves start here", in: app)
        shot("Shows")

        open("Ask", in: app)
        expect("Ask isn't ready yet", in: app)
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
        app2.staticTexts["River Journal"].firstMatch.tap()
        expect("The estuary", in: app2)
        shot("Show")
        app2.swipeUp() // the oldest episode is below the fold
        expect("The spring", in: app2)

        app2.staticTexts["The spring"].firstMatch.tap()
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

        open("Shows", in: app)
        app.staticTexts["River Journal"].firstMatch.tap()
        let unfollow = app.buttons["Unfollow"].firstMatch
        XCTAssertTrue(unfollow.waitForExistence(timeout: 5), "'Unfollow' did not appear")
        unfollow.tap()
        let confirm = app.buttons["Unfollow River Journal"].firstMatch
        XCTAssertTrue(confirm.waitForExistence(timeout: 5), "Unfollow didn't ask first")
        shot("Unfollow")
        confirm.tap()
        expect("Your shelves start here", in: app)
    }
}
