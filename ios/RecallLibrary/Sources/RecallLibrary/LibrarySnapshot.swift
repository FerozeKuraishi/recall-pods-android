import Foundation

/// The library as a file that other programs can read: specs/ios/data-schema.okf.md, "Portable snapshot".
public struct LibrarySnapshot: Equatable, Sendable {
    public struct Settings: Equatable, Sendable {
        public var wifiOnly: Bool
        public var cleanupEnabled: Bool
        public var playedAfterDays: Int
        public var deletePlayed: Bool
        public var deleteOutsideLatest: Bool
        /// Nil turns this rule off.
        public var downloadedBeforeDays: Int?
        /// An Android rule. This app never does it.
        public var deleteUnfinished: Bool
    }

    public struct SavedShow: Equatable, Sendable {
        public var feed: String
        public var title: String
        public var keepLatest: Int
        public var autoDelete: Bool
        public var episodes: [SavedEpisode]
    }

    public struct SavedEpisode: Equatable, Sendable {
        public var guid: String
        public var title: String
        public var positionMs: Int64
        public var played: Bool
        public var playedAtMs: Int64?
        public var kept: Bool
        public var autoDownloadBlocked: Bool
        public var summary: String?
        public var summaryModel: String?
    }

    public var settings: Settings
    public var shows: [SavedShow]

    /// UTF-8 JSON. The same library always gives the same bytes.
    public func json() throws -> Data {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys, .withoutEscapingSlashes]
        return try encoder.encode(self)
    }
}

// Written by hand, because Swift's own code leaves nil out. The file always has every key.

extension LibrarySnapshot: Encodable {
    private enum Key: String, CodingKey { case format, version, settings, shows }

    public func encode(to encoder: Encoder) throws {
        var file = encoder.container(keyedBy: Key.self)
        try file.encode("recall-pods-library", forKey: .format)
        try file.encode(1, forKey: .version)
        try file.encode(settings, forKey: .settings)
        try file.encode(shows.sorted { $0.feed.utf8.lexicographicallyPrecedes($1.feed.utf8) }, forKey: .shows)
    }
}

extension LibrarySnapshot.Settings: Encodable {
    private enum Key: String, CodingKey {
        case wifiOnly, cleanupEnabled, playedAfterDays, deletePlayed, deleteOutsideLatest, downloadedBeforeDays, deleteUnfinished
    }

    public func encode(to encoder: Encoder) throws {
        var file = encoder.container(keyedBy: Key.self)
        try file.encode(wifiOnly, forKey: .wifiOnly)
        try file.encode(cleanupEnabled, forKey: .cleanupEnabled)
        try file.encode(playedAfterDays, forKey: .playedAfterDays)
        try file.encode(deletePlayed, forKey: .deletePlayed)
        try file.encode(deleteOutsideLatest, forKey: .deleteOutsideLatest)
        try file.encode(downloadedBeforeDays, forKey: .downloadedBeforeDays)
        try file.encode(deleteUnfinished, forKey: .deleteUnfinished)
    }
}

extension LibrarySnapshot.SavedShow: Encodable {
    private enum Key: String, CodingKey { case feed, title, keepLatest, autoDelete, episodes }

    public func encode(to encoder: Encoder) throws {
        var file = encoder.container(keyedBy: Key.self)
        try file.encode(feed, forKey: .feed)
        try file.encode(title, forKey: .title)
        try file.encode(keepLatest, forKey: .keepLatest)
        try file.encode(autoDelete, forKey: .autoDelete)
        try file.encode(episodes.sorted { $0.guid.utf8.lexicographicallyPrecedes($1.guid.utf8) }, forKey: .episodes)
    }
}

extension LibrarySnapshot.SavedEpisode: Encodable {
    private enum Key: String, CodingKey {
        case guid, title, positionMs, played, playedAtMs, kept, autoDownloadBlocked, summary, summaryModel
    }

    public func encode(to encoder: Encoder) throws {
        var file = encoder.container(keyedBy: Key.self)
        try file.encode(guid, forKey: .guid)
        try file.encode(title, forKey: .title)
        try file.encode(String(positionMs), forKey: .positionMs) // many programs round large JSON numbers
        try file.encode(played, forKey: .played)
        try file.encode(playedAtMs.map { String($0) }, forKey: .playedAtMs)
        try file.encode(kept, forKey: .kept)
        try file.encode(autoDownloadBlocked, forKey: .autoDownloadBlocked)
        try file.encode(summary, forKey: .summary)
        try file.encode(summaryModel, forKey: .summaryModel)
    }
}

/// Whether an address can go into an export (IOS-ADR-017). A guess: only the listener knows what is private.
public enum ExportCheck: String, Sendable {
    case ready
    /// It looks like it holds a personal key.
    case mayBePrivate
    /// It holds a user name or password, so it is never exported.
    case hasPassword

    public static func of(_ address: String) -> ExportCheck {
        // Read as text, so that a broken address, or one inside another, can't hide a password.
        for rest in address.components(separatedBy: "//").dropFirst() {
            let host = rest.prefix { !"/?#".contains($0) }
            if host.contains("@") { return .hasPassword }
        }
        guard let parts = URLComponents(string: address), parts.scheme != nil else { return .ready }
        if let query = parts.query, !query.isEmpty { return .mayBePrivate }
        return parts.path.split(separator: "/").contains(where: looksLikeAKey) ? .mayBePrivate : .ready
    }

    private static func looksLikeAKey(_ part: Substring) -> Bool {
        let runs = part.split { !($0.isASCII && ($0.isLetter || $0.isNumber)) }
        if runs.contains(where: { $0.count >= 16 && $0.contains(where: \.isLetter) && $0.contains(where: \.isNumber) }) { return true }
        let digits = part.filter { $0 != "-" }
        return digits.count >= 16 && digits.allSatisfy { $0.isASCII && $0.isHexDigit }
    }
}
