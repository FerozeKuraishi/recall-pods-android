import Foundation
import Observation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

/// A show from a directory. Nothing is saved until the listener follows it.
public struct FoundPodcast: Identifiable, Equatable, Sendable {
    public var title: String
    public var author: String
    /// Always https, written the way followed shows are saved.
    public var feedUrl: String
    public var id: String { feedUrl }
    public init(title: String, author: String, feedUrl: String) {
        self.title = title
        self.author = author
        self.feedUrl = feedUrl
    }
}

/// What the listener typed, sorted before anything is sent.
public enum DirectoryRequest: Equatable, Sendable {
    case empty
    case name(String)
    /// The number in an Apple Podcasts link.
    case id(String)
    /// Any other link. Never sent, because private feeds carry their key in the address.
    case link

    public init(_ text: String) {
        let text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if text.isEmpty {
            self = .empty
        } else if let number = Self.appleNumber(text) {
            self = .id(number)
        } else {
            self = Self.isLink(text) ? .link : .name(String(text.prefix(200)))
        }
    }

    private static func appleNumber(_ text: String) -> String? {
        guard let url = try? FeedAddress(text).url, ["podcasts.apple.com", "itunes.apple.com"].contains(url.host ?? "") else { return nil }
        return url.pathComponents.lazy.filter { $0.hasPrefix("id") }.map { String($0.dropFirst(2)) }
            .first { !$0.isEmpty && $0.utf8.allSatisfy { (UInt8(ascii: "0")...UInt8(ascii: "9")).contains($0) } }
    }

    /// When in doubt it is a link, because a private link must not leave the phone. A bare "Mr.Ballen" has nothing private in it.
    private static func isLink(_ text: String) -> Bool {
        if text.contains("://") || text.lowercased().hasPrefix("feed:") { return true }
        guard !text.contains(where: \.isWhitespace), text.contains(where: { "/@=".contains($0) }) else { return false }
        do { _ = try FeedAddress(text) } catch { return error as? FeedError == .hasPassword }
        return true
    }
}

public enum DirectoryError: Error, Equatable {
    case busy, unreachable, unreadable
}

/// Finds shows by name. Tests and the debug sample replace it.
public protocol PodcastDirectory: Sendable {
    /// Throws `DirectoryError`, or `CancellationError` when the task is cancelled.
    func find(_ request: DirectoryRequest) async throws -> [FoundPodcast]
}

/// Apple's public podcast directory (IOS-ADR-013).
public struct AppleDirectory: PodcastDirectory {
    let configuration: @Sendable () -> URLSessionConfiguration

    public init() { self.init(configuration: { .ephemeral }) }
    init(configuration: @escaping @Sendable () -> URLSessionConfiguration) { self.configuration = configuration }

    public func find(_ request: DirectoryRequest) async throws -> [FoundPodcast] {
        guard let url = Self.url(for: request) else { return [] }
        do {
            let data = try await SmallFile.fetch(url, maxBytes: 1_048_576, configuration: configuration(), sameHostOnly: true)
            return try Self.parse(data)
        } catch let error as FeedError {
            throw [.status(403), .status(429)].contains(error) ? DirectoryError.busy : .unreachable
        }
    }

    static func url(for request: DirectoryRequest) -> URL? {
        switch request {
        case .empty, .link:
            return nil
        case .name(let term):
            // URLComponents would leave "+" as it is, and Apple would read it as a space.
            let plain = CharacterSet(charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~")
            return term.addingPercentEncoding(withAllowedCharacters: plain)
                .flatMap { URL(string: "https://itunes.apple.com/search?media=podcast&entity=podcast&limit=8&term=\($0)") }
        case .id(let digits):
            return URL(string: "https://itunes.apple.com/lookup?entity=podcast&id=\(digits)")
        }
    }

    static func parse(_ data: Data) throws -> [FoundPodcast] {
        guard let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let results = json["results"] as? [[String: Any]] else {
            throw DirectoryError.unreadable
        }

        var seen = Set<FeedAddress>()
        var output: [FoundPodcast] = []

        for entry in results {
            guard let feedUrlString = entry["feedUrl"] as? String else { continue }
            guard let address = try? FeedAddress(feedUrlString) else { continue }
            guard seen.insert(address).inserted else { continue }

            let name = (entry["collectionName"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            let author = (entry["artistName"] as? String) ?? ""
            let title = name.isEmpty ? address.host : name

            output.append(FoundPodcast(title: title, author: author, feedUrl: address.text))
        }

        return output
    }
}

/// The search for the screen. The words are kept only on the screen, never saved or logged.
@MainActor
@Observable
public final class PodcastFinder {
    public enum State: Equatable, Sendable {
        case idle, searching, nothing, isLink, busy, failed
        case results([FoundPodcast])
    }

    public private(set) var state = State.idle
    /// Without a directory, shows can still be followed by link.
    public var isAvailable: Bool { directory != nil }

    @ObservationIgnored private let directory: (any PodcastDirectory)?
    /// Counts searches. An answer to an older one is dropped.
    @ObservationIgnored private var number = 0

    public init(directory: (any PodcastDirectory)?) { self.directory = directory }

    public func run(_ text: String) async {
        number += 1
        let mine = number
        let request = DirectoryRequest(text)
        switch request {
        case .empty: return state = .idle
        case .link: return state = .isLink
        case .name, .id: break
        }
        guard let directory else { return state = .failed }
        state = .searching
        let answer: State
        do {
            let found = try await directory.find(request)
            answer = found.isEmpty ? .nothing : .results(found)
        } catch is CancellationError { answer = .idle } catch { answer = error as? DirectoryError == .busy ? .busy : .failed }
        if mine == number { state = answer }
    }
}
