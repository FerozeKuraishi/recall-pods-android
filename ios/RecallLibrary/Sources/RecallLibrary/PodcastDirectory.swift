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
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { self = .empty; return }

        // Apple Podcasts link: host is podcasts.apple.com or itunes.apple.com, path has /id<digits>
        if let components = URLComponents(string: "https://" + trimmed),
           let host = components.host,
           host == "podcasts.apple.com" || host == "itunes.apple.com",
           let path = components.path {
            let pattern = "^/.*?/id(\\d+)$"
            if let regex = try? NSRegularExpression(pattern: pattern),
               let match = regex.firstMatch(in: path, range: NSRange(path.startIndex..., in: path)),
               let range = Range(match.range(at: 1), in: path) {
                self = .id(String(path[range]))
                return
            }
        }

        // Link detection
        let isLink: Bool
        if trimmed.contains("://") {
            isLink = true
        } else if trimmed.lowercased().hasPrefix("feed:") {
            isLink = true
        } else if !trimmed.contains(where: \.isWhitespace) && (trimmed.contains("/") || trimmed.contains("@")) {
            do {
                _ = try FeedAddress(trimmed)
                isLink = true
            } catch let error as FeedError {
                isLink = (error == .hasPassword)
            } catch {
                isLink = false
            }
        } else {
            isLink = false
        }

        if isLink {
            self = .link
        } else {
            self = .name(String(trimmed.prefix(200)))
        }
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
            switch error {
            case .status(403), .status(429):
                throw DirectoryError.busy
            default:
                throw DirectoryError.unreachable
            }
        } catch is CancellationError {
            throw CancellationError()
        } catch {
            throw DirectoryError.unreachable
        }
    }

    static func url(for request: DirectoryRequest) -> URL? {
        switch request {
        case .empty, .link:
            return nil
        case .name(let term):
            let encoded = term.addingPercentEncoding(withAllowedCharacters: CharacterSet(charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~")) ?? term
            return URL(string: "https://itunes.apple.com/search?media=podcast&entity=podcast&limit=8&term=\(encoded)")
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
        let request = DirectoryRequest(text)
        let myNumber = number
        number += 1

        switch request {
        case .empty:
            state = .idle
            return
        case .link:
            state = .isLink
            return
        case .name, .id:
            break
        }

        guard let directory else {
            state = .failed
            return
        }

        state = .searching

        do {
            let results = try await directory.find(request)
            guard myNumber == number else { return }
            state = results.isEmpty ? .nothing : .results(results)
        } catch is CancellationError {
            guard myNumber == number else { return }
            state = .idle
        } catch let error as DirectoryError {
            guard myNumber == number else { return }
            switch error {
            case .busy:
                state = .busy
            case .unreachable, .unreadable:
                state = .failed
            }
        } catch {
            guard myNumber == number else { return }
            state = .failed
        }
    }
}
