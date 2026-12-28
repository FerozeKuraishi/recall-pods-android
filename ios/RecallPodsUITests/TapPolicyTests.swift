import XCTest

final class TapPolicyTests: XCTestCase {
    /// `worksAfter`: the tap that has an effect. nil means none does.
    private func run(worksAfter: Int?, stillThere: Bool = true) -> (outcome: TapOutcome, taps: Int) {
        var taps = 0
        let outcome = tapOnceOrTwice(
            tap: { taps += 1 },
            worked: { worksAfter.map { taps >= $0 } ?? false },
            stillThere: { stillThere }
        )
        return (outcome, taps)
    }

    func testATapThatWorksIsNotRepeated() {
        let result = run(worksAfter: 1)
        XCTAssertEqual(result.outcome, .worked)
        XCTAssertEqual(result.taps, 1)
    }

    func testAnIgnoredTapIsRepeatedOnceAndReported() {
        let result = run(worksAfter: 2)
        XCTAssertEqual(result.outcome, .workedOnRepeat)
        XCTAssertEqual(result.taps, 2)
    }

    func testTwoIgnoredTapsAreAFailure() {
        let result = run(worksAfter: nil)
        XCTAssertEqual(result.outcome, .ignoredTwice)
        XCTAssertEqual(result.taps, 2)
    }

    /// The tap did something, so a repeat could hit another control. The test's next line decides.
    func testATapIsNotRepeatedWhenItsControlIsGone() {
        let result = run(worksAfter: nil, stillThere: false)
        XCTAssertEqual(result.outcome, .controlGone)
        XCTAssertEqual(result.taps, 1)
    }
}
