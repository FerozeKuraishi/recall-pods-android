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
        let sortedShows = shows.sorted { $0.feed.utf8View.lexicographicallyPrecedes($1.feed.utf8View) }
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys, .withoutEscapingSlashes]
        return try encoder.encode(_SnapshotDocument(
            settings: settings,
            shows: sortedShows.map { show in
                _SnapshotShow(
                    feed: show.feed,
                    title: show.title,
                    keepLatest: show.keepLatest,
                    autoDelete: show.autoDelete,
                    episodes: show.episodes.sorted { $0.guid.utf8View.lexicographicallyPrecedes($1.guid.utf8View) }
                        .map { ep in
                            _SnapshotEpisode(
                                guid: ep.guid,
                                title: ep.title,
                                positionMs: ep.positionMs,
                                played: ep.played,
                                playedAtMs: ep.playedAtMs,
                                kept: ep.kept,
                                autoDownloadBlocked: ep.autoDownloadBlocked,
                                summary: ep.summary,
                                summaryModel: ep.summaryModel
                            )
                        }
                )
            }
        ))
    }
}

// MARK: - Private encoding helpers

private struct _SnapshotDocument: Encodable {
    let settings: LibrarySnapshot.Settings
    let shows: [_SnapshotShow]

    private enum CodingKeys: String, CodingKey {
        case format, version, settings, shows
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode("recall-pods-library", forKey: .format)
        try c.encode(1, forKey: .version)
        try c.encode(settings, forKey: .settings)
        try c.encode(shows, forKey: .shows)
    }
}

private struct _SnapshotShow: Encodable {
    let feed: String
    let title: String
    let keepLatest: Int
    let autoDelete: Bool
    let episodes: [_SnapshotEpisode]
}

private struct _SnapshotEpisode: Encodable {
    let guid: String
    let title: String
    let positionMs: Int64
    let played: Bool
    let playedAtMs: Int64?
    let kept: Bool
    let autoDownloadBlocked: Bool
    let summary: String?
    let summaryModel: String?

    private enum CodingKeys: String, CodingKey {
        case guid, title, positionMs, played, playedAtMs, kept, autoDownloadBlocked, summary, summaryModel
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(guid, forKey: .guid)
        try c.encode(title, forKey: .title)
        try c.encode(String(positionMs), forKey: .positionMs)
        try c.encode(played, forKey: .played)
        try c.encodeIfPresent(playedAtMs.map { String($0) }, forKey: .playedAtMs)
        try c.encode(kept, forKey: .kept)
        try c.encode(autoDownloadBlocked, forKey: .autoDownloadBlocked)
        try c.encode(summary ?? "", forKey: .summary)
        try c.encode(summaryModel ?? "", forKey: .summaryModel)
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
        guard let components = URLComponents(string: address),
              let scheme = components.scheme, !scheme.isEmpty
        else {
            return .ready
        }

        // 1. User or password (including empty ones).
        if components.user != nil || components.password != nil {
            return .hasPassword
        }

        // 2. Non-empty query.
        if let query = components.query, !query.isEmpty {
            return .mayBePrivate
        }

        // 3. Check each path segment.
        guard let path = components.path else {
            return .ready
        }

        for part in path.split(separator: "/", omittingEmptySubsequences: true) {
            let segment = String(part)

            // 16+ consecutive ASCII letters+digits with at least one letter and one digit.
            var run = 0
            var hasLetter = false
            var hasDigit = false
            for scalar in segment.unicodeScalars {
                if (scalar >= "0" && scalar <= "9") {
                    run += 1
                    hasDigit = true
                } else if (scalar >= "a" && scalar <= "z") || (scalar >= "A" && scalar <= "Z") {
                    run += 1
                    hasLetter = true
                } else {
                    if run >= 16 && hasLetter && hasDigit { return .mayBePrivate }
                    run = 0
                    hasLetter = false
                    hasDigit = false
                }
            }
            if run >= 16 && hasLetter && hasDigit { return .mayBePrivate }

            // Part without hyphens is only hex digits, 16 or more.
            let noHyphens = segment.filter { $0 != "-" }
            if noHyphens.count >= 16 && !noHyphens.isEmpty
                && noHyphens.allSatisfy({ $0.isHexDigit })
            {
                return .mayBePrivate
            }
        }

        return .ready
    }
}
