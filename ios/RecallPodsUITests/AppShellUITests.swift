import XCTest

@MainActor
final class AppShellUITests: XCTestCase {
    func testEveryTabOpensItsScreen() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launch()

        let pairs: [(title: String, emptyTitle: String)] = [
            ("Latest", "No episodes here yet"),
            ("Shows", "Your shelves start here"),
            ("Add", "Adding shows isn't ready yet"),
            ("Ask", "Ask isn't ready yet"),
            ("Storage", "Nothing stored yet"),
        ]

        for pair in pairs {
            let button = app.tabBars.buttons[pair.title]
            XCTAssertTrue(button.waitForExistence(timeout: 10), "Tab button '\(pair.title)' did not appear")
            button.tap()

            let emptyLabel = app.staticTexts[pair.emptyTitle]
            XCTAssertTrue(emptyLabel.waitForExistence(timeout: 5), "Empty title '\(pair.emptyTitle)' did not appear after tapping '\(pair.title)'")

            let screenshot = XCUIScreen.main.screenshot()
            let attachment = XCTAttachment(screenshot: screenshot)
            attachment.lifetime = .keepAlways
            attachment.name = pair.title
            add(attachment)
        }
    }

    func testFindAPodcastOpensAdd() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launch()

        let findButton = app.buttons["Find a podcast"]
        XCTAssertTrue(findButton.waitForExistence(timeout: 10), "'Find a podcast' button did not appear")
        findButton.tap()

        let emptyLabel = app.staticTexts["Adding shows isn't ready yet"]
        XCTAssertTrue(emptyLabel.waitForExistence(timeout: 5), "'Adding shows isn't ready yet' did not appear after tapping 'Find a podcast'")
    }
}
