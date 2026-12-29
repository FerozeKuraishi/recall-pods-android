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
        Data()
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
        .ready
    }
}
