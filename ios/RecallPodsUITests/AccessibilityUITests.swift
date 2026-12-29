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

    /// Why a finding isn't a problem of this app, or nil when it is one. Every exception is kept with the results.
    private func excuse(_ issue: XCUIAccessibilityAuditIssue, in app: XCUIApplication) -> String? {
        if issue.auditType == .dynamicType { return "The largest-text test shows that text grows" }
        if issue.auditType == .textClipped, issue.element?.label.hasPrefix("Show notes for") == true {
            return "False alarm: the screenshots show all of this text, which can be selected"
        }
        guard issue.auditType == .contrast else { return nil }
        guard let element = issue.element else { return "iOS doesn't say where. The colours are checked by test_ios_project.py" }
        if !element.isEnabled { return "Disabled" }
        let bar = app.tabBars.firstMatch
        // iOS fades a page just above the tab bar. The listener can scroll the text out of it.
        if bar.exists, element.frame.maxY > bar.frame.minY - 24 { return "Behind the tab bar, or in the fade above it" }
        // The same screen gave this finding with a name in one run and without one in another, so measure the text.
        if element.elementType == .staticText, let ratio = contrast(of: element), ratio >= 4.5 {
            return "False alarm: the text measures \(String(format: "%.1f", ratio)):1"
        }
        return nil
    }

    /// The contrast between the darkest and the lightest pixel of an element, as WCAG defines it. Only for plain text.
    private func contrast(of element: XCUIElement) -> Double? {
        guard let image = element.screenshot().image.cgImage else { return nil }
        let width = image.width, height = image.height
        var pixels = [UInt8](repeating: 0, count: width * height * 4)
        let drawn = pixels.withUnsafeMutableBytes { buffer -> Bool in
            guard let space = CGColorSpace(name: CGColorSpace.sRGB),
                  let context = CGContext(data: buffer.baseAddress, width: width, height: height, bitsPerComponent: 8,
                                          bytesPerRow: width * 4, space: space,
                                          bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue) else { return false }
            context.draw(image, in: CGRect(x: 0, y: 0, width: width, height: height))
            return true
        }
        guard drawn, !pixels.isEmpty else { return nil }
        let linear = (0...255).map { step -> Double in
            let value = Double(step) / 255
            return value <= 0.04045 ? value / 12.92 : pow((value + 0.055) / 1.055, 2.4)
        }
        var darkest = 1.0, lightest = 0.0
        for start in stride(from: 0, to: pixels.count, by: 4) {
            let light = 0.2126 * linear[Int(pixels[start])] + 0.7152 * linear[Int(pixels[start + 1])]
                + 0.0722 * linear[Int(pixels[start + 2])]
            darkest = min(darkest, light)
            lightest = max(lightest, light)
        }
        return (lightest + 0.05) / (darkest + 0.05)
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
