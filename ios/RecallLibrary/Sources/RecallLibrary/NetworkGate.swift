import Foundation
import RecallRules

/// The latest network facts and the Wi-Fi only setting, readable from any thread while bytes arrive.
/// Unchecked because every access holds the lock.
public final class NetworkGate: @unchecked Sendable {
    private let lock = NSLock()
    private var facts: NetworkFacts?
    private var wifiOnly = true

    /// Waits until it hears about a network.
    public init() {}

    public func set(facts: NetworkFacts?) { lock.withLock { self.facts = facts } }
    public func set(wifiOnly: Bool) { lock.withLock { self.wifiOnly = wifiOnly } }
    var isWifiOnly: Bool { lock.withLock { wifiOnly } }
    public var decision: NetworkDecision { lock.withLock { NetworkRule.decide(facts, wifiOnly: wifiOnly) } }
}
