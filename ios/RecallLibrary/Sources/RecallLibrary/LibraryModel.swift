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

    /// Runs after a follow, refresh, unfollow or new episode count was saved, so downloads can start or stop.
    @ObservationIgnored public var onChange: (@MainActor () async -> Void)?

    private let store: LibraryStore
    private let reader: any FeedReading
    private let now: @Sendable () -> Int64

    public init(store: LibraryStore, reader: any FeedReading, now: @escaping @Sendable () -> Int64) {
        self.store = store
        self.reader = reader
        self.now = now
    }

    /// Reads the saved library. No network.
    public func load() async {
        _ = await reload()
    }

    /// Reads the store into local constants, then assigns both.
    /// Returns true on success, false after setting the error message.
    private func reload() async -> Bool {
        do {
            let newShows = try await store.shows()
            let newLatest = try await store.latest(now: now())
            shows = newShows
            latest = newLatest
            return true
        } catch {
            message = Message(text: "The library couldn't be read. Try again.", isError: true)
            return false
        }
    }

    /// Follows the pasted link. Returns the show, or nil after setting an error message.
    @discardableResult
    public func follow(_ pasted: String, keepLatest: Int = 3) async -> Show? {
        guard !isBusy else { return nil }
        message = nil
        isBusy = true
        defer { isBusy = false }

        let address: FeedAddress
        do {
            address = try FeedAddress(pasted)
        } catch {
            message = Message(text: errorText(error), isError: true)
            return nil
        }

        do {
            let existing = try await store.shows()
            if let match = existing.first(where: { $0.feedUrl == address.text }) {
                message = Message(text: "You already follow \(match.title).")
                return match
            }
        } catch {
            message = Message(text: "The library couldn't be read. Try again.", isError: true)
            return nil
        }

        do {
            var feed = try await reader.read(address)
            if feed.title.isEmpty { feed.title = address.host }
            try await store.follow(feedUrl: address.text, feed: feed, keepLatest: keepLatest, now: now())
            let loadOK = await reload()
            if !loadOK { return nil }
            message = Message(text: "Following \(feed.title).")
            await onChange?()
            let updated = try? await store.shows()
            return updated?.first(where: { $0.feedUrl == address.text })
        } catch is CancellationError {
            return nil
        } catch {
            message = Message(text: errorText(error), isError: true)
            return nil
        }
    }

    /// Checks every feed for new episodes. One failing feed doesn't stop the others.
    public func refreshAll() async {
        guard !isBusy else { return }
        message = nil
        isBusy = true
        defer { isBusy = false }

        let allShows: [Show]
        do {
            allShows = try await store.shows()
        } catch {
            message = Message(text: "The library couldn't be read. Try again.", isError: true)
            return
        }

        guard !allShows.isEmpty else { return }

        var newEpisodeCount = 0
        var failedCount = 0
        var wasCancelled = false

        for show in allShows {
            do {
                let address = try FeedAddress(show.feedUrl)
                let feed = try await reader.read(address)
                let added = try await store.refresh(showId: show.id, feed: feed)
                newEpisodeCount += added
            } catch is CancellationError {
                wasCancelled = true
                break
            } catch let error as LibraryError {
                if case .showNotFound = error { continue }
                failedCount += 1
            } catch {
                failedCount += 1
            }
        }

        let loadOK = await reload()
        await onChange?()

        if wasCancelled { return }
        if !loadOK { return }

        let episodeText: String
        switch newEpisodeCount {
        case 0:  episodeText = "No new episodes."
        case 1:  episodeText = "1 new episode."
        default: episodeText = "\(newEpisodeCount) new episodes."
        }

        if failedCount == 0 {
            message = Message(text: episodeText)
        } else {
            let failText: String
            switch failedCount {
            case 1:  failText = "1 show couldn't be checked."
            default: failText = "\(failedCount) shows couldn't be checked."
            }
            message = Message(text: "\(episodeText) \(failText)", isError: true)
        }
    }

    public func setKeepLatest(_ show: Show, count: Int) async {
        message = nil
        do {
            try await store.setKeepLatest(showId: show.id, count: count)
        } catch {
            _ = await reload()
            message = Message(text: errorText(error), isError: true)
            return
        }
        await load()
        await onChange?()
    }

    /// Returns true when the show is gone.
    @discardableResult
    public func unfollow(_ show: Show) async -> Bool {
        message = nil
        do {
            try await store.unfollow(showId: show.id)
        } catch {
            _ = await reload()
            message = Message(text: errorText(error), isError: true)
            return false
        }
        if await reload() { message = Message(text: "Unfollowed \(show.title).") }
        await onChange?()
        return true
    }

    public func episodes(of show: Show) async -> [Episode] {
        (try? await store.episodes(showId: show.id)) ?? []
    }

    private func errorText(_ error: Error) -> String {
        if let feedError = error as? FeedError {
            switch feedError {
            case .badAddress:
                return "That isn't a feed link. Paste an address that starts with https://."
            case .hasPassword:
                return "Links that contain a user name or password aren't supported yet."
            case .status(let code):
                switch code {
                case 401, 403:
                    return "The server refused access (HTTP \(code))."
                case 404, 410:
                    return "The feed is no longer at this address (HTTP \(code))."
                default:
                    return "The server answered with an error (HTTP \(code))."
                }
            case .tooLarge:
                return "This feed is too large to load."
            case .redirectRefused:
                return "This link leads to an address that isn't secure, so it wasn't opened."
            case .unreachable:
                return "Could not reach the server over a secure connection. Check your connection and the link."
            case .notAFeed:
                return "This link isn't a podcast feed."
            }
        }
        if let libraryError = error as? LibraryError {
            switch libraryError {
            case .episodeLoaded:
                return "Stop playback of this show first."
            case .hasDownloads:
                return "Remove this show's downloads first."
            case .showNotFound:
                return "You no longer follow this show."
            case .invalidEpisodeCount:
                return "Choose at least one episode."
            default:
                return "The library couldn't be saved. Try again."
            }
        }
        return "The library couldn't be saved. Try again."
    }
}
