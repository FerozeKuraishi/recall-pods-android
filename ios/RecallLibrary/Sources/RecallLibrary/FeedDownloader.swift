import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

/// Fetches and reads a feed. Tests and the debug sample replace it.
public protocol FeedReading: Sendable {
    /// Throws `FeedError`, or `CancellationError` when the task is cancelled.
    func read(_ address: FeedAddress) async throws -> ParsedFeed
}

public struct FeedDownloader: FeedReading {
    let maxBytes: Int
    let configuration: @Sendable () -> URLSessionConfiguration

    public init() { self.init(maxBytes: 24 * 1024 * 1024) }

    init(maxBytes: Int, configuration: @escaping @Sendable () -> URLSessionConfiguration = { .ephemeral }) {
        self.maxBytes = maxBytes
        self.configuration = configuration
    }

    public func read(_ address: FeedAddress) async throws -> ParsedFeed { ParsedFeed(title: "") }
}
