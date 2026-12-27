import Network
import RecallRules

/// Turns the phone's network news into facts for the download rule. It decides nothing itself.
enum NetworkMonitor {
    static func facts() -> AsyncStream<NetworkFacts> {
        // Only the latest news matters.
        AsyncStream(bufferingPolicy: .bufferingNewest(1)) { continuation in
            let monitor = NWPathMonitor()
            monitor.pathUpdateHandler = { continuation.yield(NetworkFacts($0)) }
            continuation.onTermination = { _ in monitor.cancel() }
            monitor.start(queue: DispatchQueue(label: "app.recall.pods.network"))
        }
    }
}

extension NetworkFacts {
    init(_ path: NWPath) {
        self.init(
            usable: path.status == .satisfied,
            wifi: path.usesInterfaceType(.wifi),
            cellular: path.usesInterfaceType(.cellular),
            wired: path.usesInterfaceType(.wiredEthernet),
            otherTransport: path.usesInterfaceType(.other) || path.usesInterfaceType(.loopback),
            expensive: path.isExpensive,
            constrained: path.isConstrained)
    }
}
