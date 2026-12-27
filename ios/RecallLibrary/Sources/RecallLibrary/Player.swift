import Foundation
import Observation
import RecallRules

/// What to play. Saved files have no telling name, so their type is found from the first bytes.
public struct AudioSource: Equatable, Sendable {
    public var url: URL
    public var mime: String?
}

/// News from the engine about what it has loaded.
public enum PlayerEvent: Equatable, Sendable {
    /// The audio can play. The length is nil when it isn't known.
    case ready(durationMs: Int64?)
    /// Time has passed. Sent about once a second.
    case time
    case ended, failed
    /// Something other than the listener paused it for good, such as unplugged headphones.
    case paused
    case interrupted, interruptionEnded(mayResume: Bool)
}

/// Makes the sound. The app uses AVPlayer, the tests a fake. It decides nothing itself (IOS-ADR-010).
@MainActor
public protocol AudioEngine: AnyObject {
    /// The number is the one given to `load`, so late news can be recognized.
    var onEvent: (@MainActor (Int, PlayerEvent) -> Void)? { get set }
    var positionMs: Int64 { get }
    var durationMs: Int64? { get }
    /// Prepares without playing, then sends `ready` or `failed`.
    func load(_ source: AudioSource, number: Int)
    func play()
    func pause()
    func seek(toMs: Int64)
    func unload()
}

/// Plays one episode at a time and remembers where the listener stopped.
@MainActor
@Observable
public final class Player {
    public struct Current: Equatable, Sendable, Identifiable {
        public var episode: Episode
        public var showTitle: String
        /// Playing without a file on the phone.
        public var isStream: Bool
        public var id: Int64 { episode.id }
    }

    public private(set) var current: Current?
    /// What the listener asked for. Also true while the audio is still loading.
    public private(set) var isPlaying = false
    public private(set) var isLoading = false
    public private(set) var positionMs: Int64 = 0
    /// The real length, once known.
    public private(set) var durationMs: Int64?
    public private(set) var problem: String?

    /// Runs after anything but the time changed, so the lock screen can follow.
    @ObservationIgnored public var onChange: (@MainActor () -> Void)?

    /// `onPlayed` runs after an episode was heard to the end and saved as played.
    public init(store: LibraryStore, files: MediaFiles, engine: any AudioEngine, now: @escaping @Sendable () -> Int64,
                onPlayed: @escaping @MainActor () async -> Void) {
    }

    /// Plays an episode, or goes on if it is loaded. Without a file on the phone it plays only when `streaming` is true.
    public func play(_ episode: Episode, showTitle: String, streaming: Bool = false) {}

    public func toggle() {}
    public func pause() {}
    public func resume() {}
    public func seek(to ms: Int64) {}
    public func skip(by ms: Int64) {}

    /// Unloads the episode, so its file may be removed.
    public func stop() {}

    /// Saves the position and waits until everything is saved. For when the app leaves the front.
    public func checkpoint() async {}

    /// Waits for everything asked for so far. For tests.
    func settle() async {}
}
