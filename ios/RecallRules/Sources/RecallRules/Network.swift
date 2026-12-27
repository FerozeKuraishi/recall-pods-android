/// What the phone reports about its current network. The app fills this in, so the rule needs no Apple frameworks.
public struct NetworkFacts: Equatable, Sendable {
    public var usable: Bool
    public var wifi: Bool
    public var cellular: Bool
    public var wired: Bool
    /// Any other kind, such as a VPN that hides what is underneath.
    public var otherTransport: Bool
    /// Mobile data or a personal hotspot.
    public var expensive: Bool
    /// Low Data Mode.
    public var constrained: Bool

    public init(
        usable: Bool, wifi: Bool, cellular: Bool, wired: Bool, otherTransport: Bool, expensive: Bool, constrained: Bool
    ) {
        self.usable = usable
        self.wifi = wifi
        self.cellular = cellular
        self.wired = wired
        self.otherTransport = otherTransport
        self.expensive = expensive
        self.constrained = constrained
    }
}

public enum NetworkDecision: Equatable, Sendable {
    case allowed, waitForWifi, waitForConnection
}

public enum NetworkRule {
    /// Decides whether files may download now. Unknown facts mean wait (IOS-ADR-009).
    public static func decide(_ facts: NetworkFacts?, wifiOnly: Bool) -> NetworkDecision {
        guard let facts, facts.usable else { return .waitForConnection }
        if !wifiOnly { return .allowed }
        if facts.wifi && !facts.cellular && !facts.wired && !facts.otherTransport
            && !facts.expensive && !facts.constrained {
            return .allowed
        }
        return .waitForWifi
    }
}

/// Says when a running transfer must check the network again. One per transfer.
public struct TransferGate: Sendable {
    public let everyMs: Int64
    private var lastCheck: Int64?

    public init(everyMs: Int64 = 1000) { self.everyMs = everyMs }

    /// True when a check is due, and remembers that it was. Times are milliseconds.
    public mutating func isDue(now: Int64) -> Bool {
        guard let last = lastCheck else {
            lastCheck = now
            return true
        }
        let (diff, overflow) = now.subtractingReportingOverflow(last)
        if overflow || diff < 0 || diff >= everyMs { // below zero: the clock moved backwards
            lastCheck = now
            return true
        }
        return false
    }
}
