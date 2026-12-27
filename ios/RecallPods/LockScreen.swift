import MediaPlayer
import RecallLibrary

/// Shows the loaded episode on the lock screen and in Control Center, and passes their buttons on.
/// They act on the loaded episode only. Nothing outside the app can choose another one.
@MainActor
final class LockScreen {
    private weak var player: Player?
    private let commands = MPRemoteCommandCenter.shared()

    init(player: Player) {
        self.player = player
        commands.skipBackwardCommand.preferredIntervals = [15]
        commands.skipForwardCommand.preferredIntervals = [30]
        on(commands.playCommand) { player, _ in player.resume() }
        on(commands.pauseCommand) { player, _ in player.pause() }
        on(commands.togglePlayPauseCommand) { player, _ in player.toggle() }
        on(commands.skipBackwardCommand) { player, _ in player.skip(by: -15_000) }
        on(commands.skipForwardCommand) { player, _ in player.skip(by: 30_000) }
        on(commands.changePlaybackPositionCommand) { player, seconds in
            if let seconds { player.seek(to: Int64(seconds * 1000)) }
        }
        player.onChange = { [weak self] in self?.update() }
        update()
    }

    private func on(_ command: MPRemoteCommand, _ action: @escaping @MainActor @Sendable (Player, TimeInterval?) -> Void) {
        command.addTarget { @Sendable [weak self] event in
            let seconds = (event as? MPChangePlaybackPositionCommandEvent)?.positionTime
            Task { @MainActor in
                if let player = self?.player { action(player, seconds) }
            }
            return .success
        }
    }

    private func update() {
        let current = player?.current
        for command in [commands.playCommand, commands.pauseCommand, commands.togglePlayPauseCommand, commands.skipBackwardCommand,
                        commands.skipForwardCommand, commands.changePlaybackPositionCommand] {
            command.isEnabled = current != nil
        }
        guard let player, let current else {
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            return
        }
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: current.episode.title,
            MPMediaItemPropertyArtist: current.showTitle,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: Double(player.positionMs) / 1000,
            MPNowPlayingInfoPropertyPlaybackRate: player.isPlaying && !player.isLoading ? 1.0 : 0.0,
        ]
        if let length = player.durationMs { info[MPMediaItemPropertyPlaybackDuration] = Double(length) / 1000 }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
}
