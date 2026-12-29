import XCTest

/// What every app test needs. Has no tests of its own.
@MainActor
class AppUITestCase: XCTestCase {
    func launch(_ mode: String, network: String = "wifi", largestText: Bool = false, dark: Bool = false) -> XCUIApplication {
        let app = XCUIApplication()
        if dark { app.launchEnvironment["RECALL_SAMPLE_APPEARANCE"] = "dark" }
        if largestText { app.launchArguments += ["-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityXXXL"] }
        app.launchEnvironment["RECALL_SAMPLE_LIBRARY"] = mode
        app.launchEnvironment["RECALL_SAMPLE_NETWORK"] = network
        app.launch()
        return app
    }

    func open(_ tab: String, in app: XCUIApplication) {
        let button = app.tabBars.buttons[tab]
        XCTAssertTrue(button.waitForExistence(timeout: 10), "Tab button '\(tab)' did not appear")
        tap(button, tab) { button.isSelected }
    }

    func expect(_ text: String, in app: XCUIApplication) {
        XCTAssertTrue(app.staticTexts[text].firstMatch.waitForExistence(timeout: 5), "'\(text)' did not appear")
    }

    /// The line also shows the size, such as "Downloaded · 3 MB".
    func expectDownloaded(in app: XCUIApplication) {
        let line = app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@", "Downloaded")).firstMatch
        XCTAssertTrue(line.waitForExistence(timeout: 10), "No episode was downloaded")
    }

    func shot(_ name: String) {
        let screenshot = XCUIScreen.main.screenshot()
        let attachment = XCTAttachment(screenshot: screenshot)
        attachment.lifetime = .keepAlways
        attachment.name = name
        add(attachment)
    }

    func follow(_ link: String, in app: XCUIApplication) {
        open("Add", in: app)
        let field = app.textFields["Feed link"]
        XCTAssertTrue(field.waitForExistence(timeout: 5), "'Feed link' text field did not appear")
        focus(field, "Feed link")
        field.typeText(link + "\n") // the keyboard can cover the button
    }

    /// Taps, and repeats the tap once if it had no effect. Every repeat is recorded, and CI allows one a run (IOS-TD-11).
    func tap(_ element: XCUIElement, _ name: String, until worked: () -> Bool) {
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

    func focus(_ field: XCUIElement, _ name: String) {
        tap(field, name) { field.value(forKey: "hasKeyboardFocus") as? Bool == true }
    }

    func shows(_ text: String, in app: XCUIApplication) -> Bool {
        app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", text)).firstMatch.exists
    }

    /// `result`: what the tap makes appear. Without it, the button itself must go.
    func tapButton(_ label: String, in app: XCUIApplication, shows result: String? = nil) {
        let button = app.buttons[label].firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 5), "Button '\(label)' did not appear")
        tap(button, label) { result.map { shows($0, in: app) } ?? !button.exists }
    }

    func tapText(_ label: String, in app: XCUIApplication, shows result: String) {
        let text = app.staticTexts[label].firstMatch
        XCTAssertTrue(text.waitForExistence(timeout: 5), "'\(label)' did not appear")
        tap(text, label) { shows(result, in: app) }
    }

    func chooseReason(_ label: String, in app: XCUIApplication) {
        let button = app.buttons[label].firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 5), "Reason '\(label)' did not appear")
        tap(button, label) { !shows("Choose a reason to see the report.", in: app) }
    }

    func openAnswerSettings(in app: XCUIApplication) {
        let button = app.buttons["AI answers"].firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 5), "Button 'AI answers' did not appear")
        tap(button, "AI answers") { app.navigationBars.buttons["Search your episodes"].exists }
    }

    /// Seconds from the slider, which reads "1:10 of 6:15". The audio goes on while a slow Mac works, so tests can't expect an exact time.
    func position(in app: XCUIApplication) -> Int {
        let slider = app.sliders["Position"].firstMatch
        XCTAssertTrue(slider.waitForExistence(timeout: 10), "The position did not appear")
        let time = (slider.value as? String ?? "").components(separatedBy: " of ")[0]
        return time.split(separator: ":").reduce(0) { $0 * 60 + (Int($1) ?? 0) }
    }

    @discardableResult
    func expectPosition(atLeast seconds: Int, in app: XCUIApplication) -> Int {
        var now = position(in: app)
        for _ in 0..<10 where now < seconds {
            Thread.sleep(forTimeInterval: 0.5)
            now = position(in: app)
        }
        XCTAssertGreaterThanOrEqual(now, seconds, "The player is at the wrong place")
        return now
    }
}
