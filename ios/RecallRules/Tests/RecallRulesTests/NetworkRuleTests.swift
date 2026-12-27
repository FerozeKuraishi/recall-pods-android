import XCTest
@testable import RecallRules

final class NetworkRuleTests: XCTestCase {

    private func facts(
        usable: Bool = true,
        wifi: Bool = false,
        cellular: Bool = false,
        wired: Bool = false,
        other: Bool = false,
        expensive: Bool = false,
        constrained: Bool = false
    ) -> NetworkFacts {
        NetworkFacts(
            usable: usable, wifi: wifi, cellular: cellular, wired: wired,
            otherTransport: other, expensive: expensive, constrained: constrained
        )
    }

    func testPlainWifiIsAllowedUnderBothSettings() {
        let f = facts(wifi: true)
        XCTAssertEqual(NetworkRule.decide(f, wifiOnly: true), .allowed)
        XCTAssertEqual(NetworkRule.decide(f, wifiOnly: false), .allowed)
    }

    func testUnknownOrUnusableNetworksWaitForAConnection() {
        XCTAssertEqual(NetworkRule.decide(nil, wifiOnly: true), .waitForConnection)
        XCTAssertEqual(NetworkRule.decide(nil, wifiOnly: false), .waitForConnection)
        let f = facts(usable: false, wifi: true)
        XCTAssertEqual(NetworkRule.decide(f, wifiOnly: true), .waitForConnection)
        XCTAssertEqual(NetworkRule.decide(f, wifiOnly: false), .waitForConnection)
    }

    func testWifiOnlyWaitsOnEverythingElse() {
        let cases: [(String, NetworkFacts)] = [
            ("cellular", facts(cellular: true)),
            ("wired", facts(wired: true)),
            ("other", facts(other: true)),
            ("no transport", facts()),
            ("wifi+cellular", facts(wifi: true, cellular: true)),
            ("wifi+wired", facts(wifi: true, wired: true)),
            ("wifi+other", facts(wifi: true, other: true)),
            ("wifi+expensive", facts(wifi: true, expensive: true)),
            ("wifi+constrained", facts(wifi: true, constrained: true)),
        ]
        for (name, f) in cases {
            XCTAssertEqual(
                NetworkRule.decide(f, wifiOnly: true), .waitForWifi, message: name
            )
        }
    }

    func testAnyNetworkAllowsEveryUsableNetwork() {
        let cases: [(String, NetworkFacts)] = [
            ("cellular", facts(cellular: true)),
            ("wired", facts(wired: true)),
            ("other", facts(other: true)),
            ("no transport", facts()),
            ("wifi+cellular", facts(wifi: true, cellular: true)),
            ("wifi+wired", facts(wifi: true, wired: true)),
            ("wifi+other", facts(wifi: true, other: true)),
            ("wifi+expensive", facts(wifi: true, expensive: true)),
            ("wifi+constrained", facts(wifi: true, constrained: true)),
        ]
        for (name, f) in cases {
            XCTAssertEqual(
                NetworkRule.decide(f, wifiOnly: false), .allowed, message: name
            )
        }
    }
}

final class TransferGateTests: XCTestCase {

    func testTheFirstCheckIsAlwaysDue() {
        var gate = TransferGate()
        XCTAssertTrue(gate.isDue(now: 0))
    }

    func testChecksAreDueOncePerSecond() {
        var gate = TransferGate()
        XCTAssertTrue(gate.isDue(now: 5000))
        XCTAssertFalse(gate.isDue(now: 5001))
        XCTAssertFalse(gate.isDue(now: 5999))
        XCTAssertTrue(gate.isDue(now: 6000))
        XCTAssertFalse(gate.isDue(now: 6500))
        XCTAssertTrue(gate.isDue(now: 7000))
    }

    func testAClockThatMovesBackwardsMakesTheCheckDue() {
        var gate = TransferGate()
        XCTAssertTrue(gate.isDue(now: 5000))
        XCTAssertTrue(gate.isDue(now: 1000))
        XCTAssertFalse(gate.isDue(now: 1500))
        XCTAssertTrue(gate.isDue(now: 2000))
    }

    func testExtremeTimesDoNotCrash() {
        var gate = TransferGate()
        XCTAssertTrue(gate.isDue(now: Int64.min))
        XCTAssertTrue(gate.isDue(now: Int64.max))
    }
}
