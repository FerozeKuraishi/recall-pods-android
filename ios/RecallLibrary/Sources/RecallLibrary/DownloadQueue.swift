import Observation
import RecallRules

/// Runs one download and saves how it ended. Tests replace it.
public protocol AudioRunning: Sendable {
    func run(_ transfer: Transfer) async -> DownloadOutcome
}

extension AudioDownloader: AudioRunning {}

/// Downloads episodes one at a time while the app is open (IOS-ADR-009).
@MainActor
@Observable
public final class DownloadQueue {
    /// Failed downloads are tried again when the app opens, until they have failed this often.
    static let maxAttempts = 3

    /// Every download that isn't finished, in the order they were asked for.
    public private(set) var transfers: [Transfer] = []
    public private(set) var wifiOnly = true
    /// Why an episode's last try failed, by episode ID. Forgotten when the app closes.
    public private(set) var problems: [Int64: DownloadProblem] = [:]

    @ObservationIgnored private let store: LibraryStore
    @ObservationIgnored private let files: MediaFiles
    @ObservationIgnored private let gate: NetworkGate
    @ObservationIgnored private let runner: any AudioRunning
    @ObservationIgnored private let now: @Sendable () -> Int64
    @ObservationIgnored private let onFinish: @MainActor () async -> Void

    /// `onFinish` runs after each finished download, so the screens can read the library again.
    public init(store: LibraryStore, files: MediaFiles, gate: NetworkGate, runner: any AudioRunning,
                now: @escaping @Sendable () -> Int64, onFinish: @escaping @MainActor () async -> Void) {
        self.store = store
        self.files = files
        self.gate = gate
        self.runner = runner
        self.now = now
        self.onFinish = onFinish
    }

    /// The app came to the front. The first call also recovers interrupted downloads.
    public func activate() async {}

    /// The app is leaving the front. Returns once nothing is downloading.
    public func deactivate() async {}

    public func networkChanged(_ facts: NetworkFacts?) async {}

    public func setWifiOnly(_ on: Bool) async {}

    /// Call after following, unfollowing, refreshing or changing how many episodes a show keeps.
    public func libraryChanged() async {}

    /// The listener asked for this episode.
    public func download(_ episodeId: Int64) async {}

    /// The listener cancelled this episode. It isn't downloaded again unless they ask.
    public func cancel(_ episodeId: Int64) async {}
}
