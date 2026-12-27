# IOS-06A, step 1 · Tests for the network rule

Create one file: `ios/RecallRules/Tests/RecallRulesTests/NetworkRuleTests.swift`. Return it as a complete FILE block. Don't change any other file.
`import XCTest` and `@testable import RecallRules` only. The stub in `Network.swift` is shown below, so the tests must compile and FAIL for now. No force unwraps, no skips.

A private helper `facts(usable: Bool = true, wifi: Bool = false, cellular: Bool = false, wired: Bool = false, other: Bool = false, expensive: Bool = false, constrained: Bool = false) -> NetworkFacts`.

`final class NetworkRuleTests: XCTestCase`
1. `testPlainWifiIsAllowedUnderBothSettings`: wifi only → `.allowed` with `wifiOnly` true and false.
2. `testUnknownOrUnusableNetworksWaitForAConnection`: for `nil` facts, and for unusable facts with wifi, expect `.waitForConnection` under both settings.
3. `testWifiOnlyWaitsOnEverythingElse`: with `wifiOnly: true`, each of these gives `.waitForWifi`: cellular; wired; other; no transport at all; wifi+cellular; wifi+wired; wifi+other; wifi+expensive; wifi+constrained. Loop over named cases and use the name as the assertion message.
4. `testAnyNetworkAllowsEveryUsableNetwork`: the same nine cases with `wifiOnly: false` all give `.allowed`. Share the list of cases with test 3.

`final class TransferGateTests: XCTestCase` (times are milliseconds)
1. `testTheFirstCheckIsAlwaysDue`: a new gate, `isDue(now: 0)` is true.
2. `testChecksAreDueOncePerSecond`: `isDue(now: 5000)` true, then 5001 false, 5999 false, 6000 true, 6500 false, 7000 true.
3. `testAClockThatMovesBackwardsMakesTheCheckDue`: due at 5000, then `isDue(now: 1000)` true, then 1500 false, 2000 true.
4. `testExtremeTimesDoNotCrash`: due at `Int64.min`, then `isDue(now: Int64.max)` is true.
