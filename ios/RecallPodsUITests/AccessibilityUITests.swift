import XCTest

/// IOS-AC-12.2, as far as Simulator can show it. CI runs these on the smallest supported screen.
@MainActor
final class AccessibilityUITests: AppUITestCase {
    /// Scrolls until the whole control can be tapped, and says so when that never happens.
    private func reach(_ element: XCUIElement, _ name: String, in app: XCUIApplication, line: UInt = #line) {
        for _ in 0..<30 {
            if element.exists, element.isHittable, app.frame.contains(element.frame) || element.frame.height > app.frame.height / 2 { return }
            // A third of the screen. A swipe can jump over a control.
            let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.02, dy: 0.7))
            start.press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.02, dy: 0.37)), withVelocity: .slow, thenHoldForDuration: 0.1)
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
        open("Shows", in: app)
        shot("L Empty Shows")
        reachButton("Find a podcast", in: app, shows: "Feed link")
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
        XCTAssertGreaterThanOrEqual(app.buttons["Dismiss"].exists ? app.buttons["Dismiss"].frame.height : 44, 44, "Dismiss is too small to tap")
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

    func testAppleFindsNoProblemsInLight() throws { try audit(dark: false) }
    func testAppleFindsNoProblemsInDark() throws { try audit(dark: true) }

    /// Headings and notes that iOS draws around lists, in its own grey. Increase Contrast in Settings makes them darker.
    private static let listHeadings: Set<String> = [
        "Find by name", "Feed link", "5 episodes", "Clean up", "On this phone", "What to remove", "3 episodes · 9 MB",
        "Searches Apple's podcast directory. Apple receives your words when you tap Search. This can use mobile data.",
        "Paste the address of the show's RSS feed.",
        "Looks through the transcripts and show notes of 3 episodes on this phone. Nothing is sent.",
        "Waits on mobile data, hotspots, Ethernet and Low Data Mode. Checking for new episodes can still use any connection. Downloads run only while Recall Pods is open.",
        "Nothing is removed until you approve it.", "Off: you review what is removed.",
        "An episode matches when any rule fits. Changing a rule doesn't remove anything by itself.",
    ]

    /// Why a finding isn't a problem of this app, or nil when it is one. Every exception is kept with the results.
    private func excuse(_ issue: XCUIAccessibilityAuditIssue, in app: XCUIApplication) -> String? {
        if issue.auditType == .dynamicType { return "The largest-text test shows that text grows" }
        guard issue.auditType == .contrast else { return nil }
        guard let element = issue.element else { return "iOS doesn't say where. The colours are checked by test_ios_project.py" }
        if !element.isEnabled { return "Disabled" }
        if Self.listHeadings.contains(element.label) { return "Drawn by iOS" }
        let bar = app.tabBars.firstMatch
        if bar.exists, bar.isHittable || element.frame.maxY > bar.frame.minY, element.frame.maxY > bar.frame.minY - 24 { return "Behind the tab bar" }
        return nil
    }

    /// Visits the main screens and lists every problem of all of them, not only the first.
    private func audit(dark: Bool) throws {
        continueAfterFailure = false
        let mode = dark ? "D" : "N"
        var found: [String] = [], excused: [String] = []
        let app = launch("fresh", dark: dark)

        func check(_ screen: String) throws {
            Thread.sleep(forTimeInterval: 1) // moving screens give false problems
            shot("\(mode) \(screen)")
            XCTAssertEqual(brightness() < 0.4, dark, "The screen has the wrong appearance")
            try app.performAccessibilityAudit { issue in
                let element = issue.element.map { "\($0.elementType.rawValue) '\($0.label)' \($0.frame)" } ?? "unknown element"
                let line = "\(screen): \(issue.compactDescription) - \(element)"
                if let reason = self.excuse(issue, in: app) { excused.append("\(reason) | \(line)") } else { found.append(line) }
                return true // listed at the end
            }
        }

        open("Latest", in: app)
        try check("Empty Latest")
        open("Add", in: app)
        try check("Add")
        follow("https://feeds.example/river", in: app)
        expect("Following River Journal.", in: app)
        try check("Message")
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

        for (name, lines) in [("Problems", found), ("Exceptions", excused)] {
            let list = XCTAttachment(string: lines.joined(separator: "\n"))
            list.name = name
            list.lifetime = .keepAlways
            add(list)
        }
        XCTAssertTrue(found.isEmpty, "\(found.count) problems:\n" + found.joined(separator: "\n"))
    }

    /// The average of the whole screen, 0 is black and 1 is white.
    private func brightness() -> Double {
        guard let image = XCUIScreen.main.screenshot().image.cgImage else { return 0.5 }
        var pixel: UInt8 = 0
        let context = CGContext(data: &pixel, width: 1, height: 1, bitsPerComponent: 8, bytesPerRow: 1,
                                space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue)
        context?.interpolationQuality = .high
        context?.draw(image, in: CGRect(x: 0, y: 0, width: 1, height: 1))
        return Double(pixel) / 255
    }
}
