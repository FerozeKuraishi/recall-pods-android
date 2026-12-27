import AVFoundation
import RecallLibrary

/// Plays with AVPlayer. It reports what happens and leaves every decision to `Player` (IOS-ADR-010).
@MainActor
final class SystemAudioEngine: AudioEngine {
    var onEvent: (@MainActor (Int, PlayerEvent) -> Void)?

    private let player = AVPlayer()
    private var number = 0
    /// AVPlayer stops reporting time when nobody holds this.
    private var timeWatch: Any?
    private var statusWatch: NSKeyValueObservation?
    private var itemWatches: [any NSObjectProtocol] = []
    /// Where a running seek will end. Until then the player still reports the old place.
    private var seekTarget: Int64?

    init() {
        // Lives as long as the app, so these are never removed.
        timeWatch = player.addPeriodicTimeObserver(forInterval: CMTime(value: 1, timescale: 1), queue: .main) { [weak self] _ in
            MainActor.assumeIsolated { self?.send(.time) }
        }
        let center = NotificationCenter.default
        _ = center.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] note in
            let kind = (note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt).flatMap(AVAudioSession.InterruptionType.init)
            let options = AVAudioSession.InterruptionOptions(rawValue: note.userInfo?[AVAudioSessionInterruptionOptionKey] as? UInt ?? 0)
            let mayResume = options.contains(.shouldResume)
            MainActor.assumeIsolated { self?.send(kind == .began ? .interrupted : .interruptionEnded(mayResume: mayResume)) }
        }
        _ = center.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { [weak self] note in
            // The headphones are gone. Going on would play out loud.
            guard note.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt == AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue else { return }
            MainActor.assumeIsolated { self?.send(.paused) }
        }
        _ = center.addObserver(forName: AVAudioSession.mediaServicesWereResetNotification, object: nil, queue: .main) { [weak self] _ in
            MainActor.assumeIsolated { self?.send(.failed) }
        }
    }

    var positionMs: Int64 { seekTarget ?? milliseconds(player.currentTime()) ?? 0 }
    var durationMs: Int64? { player.currentItem.flatMap { milliseconds($0.duration) } }

    func load(_ source: AudioSource, number: Int) {
        clear()
        self.number = number
        let options = source.mime.map { [AVURLAssetOverrideMIMETypeKey: $0] }
        let item = AVPlayerItem(asset: AVURLAsset(url: source.url, options: options))
        statusWatch = item.observe(\.status) { [weak self] item, _ in
            let status = item.status
            Task { @MainActor in self?.statusChanged(status, number: number) }
        }
        let center = NotificationCenter.default
        itemWatches = [
            center.addObserver(forName: AVPlayerItem.didPlayToEndTimeNotification, object: item, queue: .main) { [weak self] _ in
                MainActor.assumeIsolated { self?.onEvent?(number, .ended) }
            },
            center.addObserver(forName: AVPlayerItem.failedToPlayToEndTimeNotification, object: item, queue: .main) { [weak self] _ in
                MainActor.assumeIsolated { self?.onEvent?(number, .failed) }
            },
        ]
        player.replaceCurrentItem(with: item)
    }

    func play() {
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playback, mode: .spokenAudio)
            try session.setActive(true)
            player.play()
        } catch { send(.failed) }
    }

    func pause() { player.pause() }

    func seek(toMs ms: Int64) {
        seekTarget = ms
        player.seek(to: CMTime(value: ms, timescale: 1000), toleranceBefore: .zero, toleranceAfter: .zero) { [weak self] _ in
            Task { @MainActor in self?.seekEnded(ms) }
        }
    }

    func unload() {
        clear()
        // Not at once: the next episode may be about to start, and other apps' music would play in between.
        Task {
            try? await Task.sleep(for: .seconds(1))
            if player.currentItem == nil { try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation) }
        }
    }

    private func clear() {
        player.pause()
        statusWatch = nil
        for watch in itemWatches { NotificationCenter.default.removeObserver(watch) }
        itemWatches = []
        seekTarget = nil
        player.replaceCurrentItem(with: nil)
    }

    private func statusChanged(_ status: AVPlayerItem.Status, number: Int) {
        guard number == self.number else { return }
        switch status {
        case .readyToPlay: send(.ready(durationMs: durationMs))
        case .failed: send(.failed)
        default: break
        }
    }

    /// An older seek that a newer one replaced also ends.
    private func seekEnded(_ ms: Int64) {
        guard seekTarget == ms else { return }
        seekTarget = nil
        send(.time)
    }

    private func send(_ event: PlayerEvent) { onEvent?(number, event) }

    private func milliseconds(_ time: CMTime) -> Int64? {
        time.isNumeric ? Int64((time.seconds * 1000).rounded()) : nil
    }
}
