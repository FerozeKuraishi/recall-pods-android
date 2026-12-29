import XCTest

/// IOS-AC-12.2, as far as Simulator can show it. CI runs these on the smallest supported screen.
@MainActor
final class AccessibilityUITests: AppUITestCase {
    override func tearDown() async throws {
        XCUIDevice.shared.appearance = .light
    }

    /// Scrolls until the whole control can be tapped, and says so when that never happens.
    private func reach(_ element: XCUIElement, _ name: String, in app: XCUIApplication, line: UInt = #line) {
        for _ in 0..<12 {
            if element.exists, element.isHittable, app.frame.contains(element.frame) || element.frame.height > app.frame.height / 2 { return }
            app.swipeUp(velocity: .slow)
        }
        shot("Out of reach - \(name)")
        XCTFail("'\(name)' can't be reached", line: line)
    }

    private func reachButton(_ label: String, in app: XCUIApplication, shows result: String? = nil, line: UInt = #line) {
        reach(app.buttons[label].firstMatch, label, in: app, line: line)
        tapButton(label, in: app, shows: result)
    }

    func testFollowPlayProtectAndCleanUpAtTheLargestText() {
        continueAfterFailure = false
        let app = launch("fresh", largestText: true)
        open("Add", in: app)
        shot("L Add")
        let field = app.textFields["Feed link"]
        reach(field, "Feed link", in: app)
        focus(field, "Feed link")
        field.typeText("https://feeds.example/river\n")
        expect("Following River Journal.", in: app)
        shot("L Followed")

        open("Latest", in: app)
        expectDownloaded(in: app)
        shot("L Latest")
        tapText("The estuary", in: app, shows: "Episode")
        shot("L Episode")
        reachButton("Play", in: app, shows: "Pause")
        shot("L Episode playing")
        reachButton("Protect from cleanup", in: app, shows: "Stop protecting")

        // The small player must leave room for the page.
        let small = app.buttons["Now playing: The estuary"].firstMatch
        XCTAssertLessThan(small.frame.height, app.frame.height / 4, "The small player covers the page")
        tapButton("Now playing: The estuary", in: app, shows: "Stop playback")
        shot("L Now Playing")
        for label in ["Back 15 seconds", "Pause", "Forward 30 seconds"] {
            let button = app.buttons[label].firstMatch
            XCTAssertTrue(app.frame.contains(button.frame), "'\(label)' is partly off the screen")
            XCTAssertGreaterThanOrEqual(min(button.frame.width, button.frame.height), 44, "'\(label)' is too small to tap")
        }
        let before = position(in: app)
        tap(app.buttons["Forward 30 seconds"].firstMatch, "Forward 30 seconds") { position(in: app) >= before + 30 }
        reachButton("Stop playback", in: app)

        // One older download can go. The protected one stays.
        open("Shows", in: app)
        shot("L Shows")
        tap(app.staticTexts["River Journal"].firstMatch, "River Journal") { app.navigationBars["River Journal"].exists }
        shot("L Show")
        let picker = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "In Latest")).firstMatch
        reach(picker, "In Latest", in: app)
        tap(picker, "In Latest") { app.buttons["Newest episode"].exists }
        reachButton("Newest episode", in: app)
        open("Storage", in: app)
        shot("L Storage")
        let review = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Review 2 downloads")).firstMatch
        reach(review, "Review 2 downloads", in: app)
        tap(review, "Review 2 downloads") { app.buttons["Remove 2"].exists }
        shot("L Review cleanup")
        reachButton("Remove 2", in: app, shows: "Removed 2 downloads.")
        shot("L Cleaned up")
    }

    func testPlaybackCanBeControlledWithNamesAndValues() {
        continueAfterFailure = false
        let app = launch("fresh")
        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)
        open("Latest", in: app)
        expectDownloaded(in: app)
        tapText("The estuary", in: app, shows: "Episode")
        tapButton("Play", in: app, shows: "Pause")
        tapButton("Now playing: The estuary", in: app, shows: "Stop playback")
        let slider = app.sliders["Position"].firstMatch
        XCTAssertTrue(slider.waitForExistence(timeout: 10), "The slider has no name")
        XCTAssertTrue((slider.value as? String ?? "").hasSuffix(" of 6:15"), "The slider must read times, not a percentage")
        for label in ["Back 15 seconds", "Pause", "Forward 30 seconds", "Done"] { XCTAssertTrue(app.buttons[label].exists, "Nothing is called '\(label)'") }
    }

    func testAppleFindsNoProblemsInLight() throws { try audit(.light) }
    func testAppleFindsNoProblemsInDark() throws { try audit(.dark) }

    /// Visits the main screens and lists every problem of all of them, not only the first.
    private func audit(_ appearance: XCUIDevice.Appearance) throws {
        continueAfterFailure = false
        XCUIDevice.shared.appearance = appearance
        let mode = appearance == .dark ? "D" : "N"
        var found: [String] = []
        let app = launch("fresh")

        func check(_ screen: String) throws {
            Thread.sleep(forTimeInterval: 1) // moving screens give false problems
            shot("\(mode) \(screen)")
            try app.performAccessibilityAudit { issue in
                let element = issue.element.map { "\($0.elementType.rawValue) '\($0.label)' \($0.frame)" } ?? "unknown element"
                found.append("\(screen): \(issue.compactDescription) - \(element)")
                return true // listed at the end
            }
        }

        open("Latest", in: app)
        try check("Empty Latest")
        open("Add", in: app)
        try check("Add")
        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)
        open("Latest", in: app)
        expectDownloaded(in: app)
        try check("Latest")
        tapText("The estuary", in: app, shows: "Episode")
        tapButton("Play", in: app, shows: "Pause")
        try check("Episode")
        tapButton("Now playing: The estuary", in: app, shows: "Stop playback")
        try check("Now Playing")
        tapButton("Stop playback", in: app)
        open("Shows", in: app)
        try check("Shows")
        tapText("River Journal", in: app, shows: "Unfollow")
        try check("Show")
        open("Ask", in: app)
        XCTAssertTrue(app.textFields["Words to find"].waitForExistence(timeout: 20), "Nothing became searchable")
        try check("Ask")
        open("Storage", in: app)
        try check("Storage")
        tapButton("Cleanup rules", in: app, shows: "Off: you review what is removed.")
        try check("Cleanup rules")

        let list = XCTAttachment(string: found.joined(separator: "\n"))
        list.name = "Problems"
        list.lifetime = .keepAlways
        add(list)
        XCTAssertTrue(found.isEmpty, "\(found.count) problems:\n" + found.joined(separator: "\n"))
    }
}
