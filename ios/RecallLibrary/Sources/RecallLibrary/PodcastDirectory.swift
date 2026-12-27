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

    public init(_ text: String) { self = .empty }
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

    public func find(_ request: DirectoryRequest) async throws -> [FoundPodcast] { [] }

    static func url(for request: DirectoryRequest) -> URL? { nil }

    static func parse(_ data: Data) throws -> [FoundPodcast] { [] }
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

    public func run(_ text: String) async {}
}
