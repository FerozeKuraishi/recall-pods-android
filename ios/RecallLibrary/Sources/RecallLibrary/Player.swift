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

    private enum Phase { case empty, loading, ready, ended, failed }

    @ObservationIgnored private let store: LibraryStore
    @ObservationIgnored private let files: MediaFiles
    @ObservationIgnored private let engine: any AudioEngine
    @ObservationIgnored private let now: @Sendable () -> Int64
    @ObservationIgnored private let onPlayed: @MainActor () async -> Void

    @ObservationIgnored private var phase = Phase.empty { didSet { isLoading = phase == .loading } }
    /// Counts loads. News with another number is about something no longer loaded.
    @ObservationIgnored private var number = 0
    /// Where to start once the audio is ready.
    @ObservationIgnored private var startMs: Int64 = 0
    /// Set when the listener picks a place before the audio is ready.
    @ObservationIgnored private var chosenMs: Int64?
    @ObservationIgnored private var resumesAfterInterruption = false
    @ObservationIgnored private var saveGate = TransferGate(everyMs: 5000)
    /// The last store work asked for. New work waits for it, so saves can't overtake each other.
    @ObservationIgnored private var lastWork: Task<Void, Never>?

    /// `onPlayed` runs after an episode was heard to the end and saved as played.
    public init(store: LibraryStore, files: MediaFiles, engine: any AudioEngine, now: @escaping @Sendable () -> Int64,
                onPlayed: @escaping @MainActor () async -> Void) {
        self.store = store
        self.files = files
        self.engine = engine
        self.now = now
        self.onPlayed = onPlayed
        engine.onEvent = { [weak self] number, event in self?.handle(event, number: number) }
    }

    // MARK: - For the listener

    /// Plays an episode, or goes on if it is loaded. Without a file on the phone it plays only when `streaming` is true.
    public func play(_ episode: Episode, showTitle: String, streaming: Bool = false) {
        if current?.id == episode.id, current?.isStream == streaming || phase != .failed {
            if !isPlaying { resume() }
            return
        }
        letGo()
        current = Current(episode: episode, showTitle: showTitle, isStream: streaming)
        isPlaying = true
        positionMs = max(0, episode.positionMs)
        durationMs = nil
        load()
        onChange?()
    }

    public func toggle() { isPlaying ? pause() : resume() }

    public func pause() {
        resumesAfterInterruption = false
        halt()
    }

    public func resume() {
        guard current != nil else { return }
        resumesAfterInterruption = false
        problem = nil
        isPlaying = true
        switch phase {
        case .empty, .loading: break
        case .ready: engine.play()
        case .ended:
            move(to: 0)
            engine.play()
        case .failed: load()
        }
        onChange?()
    }

    public func seek(to ms: Int64) {
        guard current != nil else { return }
        switch phase {
        case .ready, .ended:
            move(to: ms)
            if !isPlaying { save() } // while playing, time passing saves it
        case .empty, .loading, .failed:
            positionMs = PlaybackRule.seek(to: ms, durationMs: nil)
            chosenMs = positionMs
        }
        onChange?()
    }

    public func skip(by ms: Int64) {
        if phase == .ready { positionMs = engine.positionMs }
        seek(to: positionMs + ms)
    }

    /// Unloads the episode, so its file may be removed.
    public func stop() {
        guard let id = current?.id else { return }
        letGo()
        number += 1
        phase = .empty
        current = nil
        isPlaying = false
        positionMs = 0
        durationMs = nil
        problem = nil
        enqueue { await $0.store.closePlayback(id) }
        onChange?()
    }

    /// Saves the position and waits until everything is saved. For when the app leaves the front.
    public func checkpoint() async {
        save()
        await settle()
    }

    /// Waits for everything asked for so far.
    func settle() async { await lastWork?.value }

    // MARK: - Loading

    private func load() {
        guard let current else { return }
        number += 1
        phase = .loading
        problem = nil
        let mine = number
        enqueue { player in
            guard mine == player.number else { return }
            let opened: OpenedEpisode
            do { opened = try await player.store.openForPlayback(current.id, files: player.files) } catch {
                if mine == player.number { player.fail("This episode couldn't be opened.") }
                return
            }
            guard mine == player.number else { return }
            player.startMs = opened.positionMs
            if let file = opened.file {
                player.engine.load(file, number: mine)
            } else if current.isStream, let address = try? FeedAddress(opened.link) {
                player.engine.load(AudioSource(url: address.url, mime: nil), number: mine)
            } else {
                player.fail(current.isStream ? "The link isn't secure, so it wasn't opened." : "This episode isn't on the phone. Download it first.")
            }
        }
    }

    private func letGo() {
        save()
        engine.unload()
        resumesAfterInterruption = false
        chosenMs = nil
    }

    private func fail(_ text: String) {
        save(at: positionMs) // a broken engine no longer knows its position
        phase = .failed
        isPlaying = false
        resumesAfterInterruption = false
        problem = text
        engine.unload()
        onChange?()
    }

    // MARK: - News from the engine

    private func handle(_ event: PlayerEvent, number: Int) {
        guard number == self.number, let id = current?.id else { return }
        switch event {
        case .ready(let length):
            guard phase == .loading else { return }
            phase = .ready
            durationMs = length
            let start = PlaybackRule.start(savedMs: chosenMs ?? startMs, durationMs: length)
            chosenMs = nil
            positionMs = start
            if start > 0 { engine.seek(toMs: start) }
            if isPlaying { engine.play() }
        case .time:
            guard phase == .ready else { return }
            positionMs = engine.positionMs
            durationMs = engine.durationMs ?? durationMs
            if isPlaying, saveGate.isDue(now: now()) { save() }
            return
        case .ended:
            guard phase == .ready else { return }
            phase = .ended
            isPlaying = false
            positionMs = durationMs ?? engine.positionMs
            let time = now()
            enqueue { player in
                _ = try? await player.store.markPlayed(id, now: time)
                await player.onPlayed()
            }
        case .failed: fail("This episode couldn't be played.")
        case .paused: pause()
        case .interrupted:
            let wasPlaying = isPlaying
            halt()
            resumesAfterInterruption = resumesAfterInterruption || wasPlaying
        case .interruptionEnded(let mayResume):
            let resumes = resumesAfterInterruption && mayResume
            resumesAfterInterruption = false
            if resumes { resume() }
        }
        onChange?()
    }

    // MARK: - Helpers

    private func halt() {
        isPlaying = false
        if phase == .ready {
            engine.pause()
            positionMs = engine.positionMs
            save()
        }
        onChange?()
    }

    private func move(to ms: Int64) {
        phase = .ready
        positionMs = PlaybackRule.seek(to: ms, durationMs: durationMs)
        engine.seek(toMs: positionMs)
    }

    /// Only once the audio is ready: before that, the engine's position says nothing about the listener's place.
    private func save(at ms: Int64? = nil) {
        guard phase == .ready, let id = current?.id else { return }
        let ms = PlaybackRule.positionToSave(ms ?? engine.positionMs, durationMs: engine.durationMs ?? durationMs, ended: false)
        enqueue { _ = try? await $0.store.savePosition(id, ms: ms) }
    }

    private func enqueue(_ work: @escaping @MainActor (Player) async -> Void) {
        let before = lastWork
        lastWork = Task {
            await before?.value
            await work(self)
        }
    }
}
