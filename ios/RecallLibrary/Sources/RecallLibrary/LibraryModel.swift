import Observation

/// What the screens show. Every change goes through the store first.
@MainActor
@Observable
public final class LibraryModel {
    public struct Message: Equatable, Sendable {
        public var text: String
        public var isError: Bool
        public init(text: String, isError: Bool = false) {
            self.text = text
            self.isError = isError
        }
    }

    public private(set) var shows: [Show] = []
    public private(set) var latest: [Episode] = []
    /// True while a follow or refresh runs. The screens disable their buttons.
    public private(set) var isBusy = false
    public var message: Message?

    private let store: LibraryStore
    private let reader: any FeedReading
    private let now: @Sendable () -> Int64

    public init(store: LibraryStore, reader: any FeedReading, now: @escaping @Sendable () -> Int64) {
        self.store = store
        self.reader = reader
        self.now = now
    }

    /// Reads the saved library. No network.
    public func load() async {}

    /// Follows the pasted link. Returns the show, or nil after setting an error message.
    @discardableResult
    public func follow(_ pasted: String, keepLatest: Int = 3) async -> Show? { nil }

    /// Checks every feed for new episodes. One failing feed doesn't stop the others.
    public func refreshAll() async {}

    public func setKeepLatest(_ show: Show, count: Int) async {}

    /// Returns true when the show is gone.
    @discardableResult
    public func unfollow(_ show: Show) async -> Bool { false }

    public func episodes(of show: Show) async -> [Episode] { [] }
}
