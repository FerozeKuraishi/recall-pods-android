# IOS-07D · Mini-player, Now Playing and the play button

SwiftUI, iOS 17 minimum, Swift 6 mode. Return complete FILE blocks for exactly the files named here, all under `ios/RecallPods/`. `Player` is read-only.
No networking, files, logging, timers, AVFoundation, force unwraps or new dependencies. System text styles and colors only. No fixed heights.
`Player` is in the environment: `@Environment(Player.self) private var player`. Only show its state and call its functions, which are not async.

## `PlayerViews.swift` (new)
- `func clock(_ ms: Int64) -> String`: `0:00`, `12:05`, `1:02:03`. Negative counts as 0.
- `struct PlayControl: View` with `episode: Episode`, `showTitle: String`, `isSaved: Bool`. Shown on the episode page.
  When `player.current?.id == episode.id`: one prominent button, "Pause" (`pause.fill`) while `player.isPlaying`, otherwise "Play" (`play.fill`), calling `player.toggle()`.
  Otherwise, when `isSaved`: a prominent button "Play" (`play.fill`) calling `player.play(episode, showTitle: showTitle)`. Not saved: a bordered button "Play without downloading" (`play`) calling `player.play(episode, showTitle: showTitle, streaming: true)` and under it, in `.caption` secondary: `Uses your current connection, including mobile data.`
- `struct MiniPlayer: View`. Nothing when `player.current` is nil. Otherwise a rounded bar on `.regularMaterial`, padded horizontally like `MessageBar`:
  a plain button with the episode title (`.subheadline`, bold, one line) and under it `player.problem` in red, or else the show title, secondary, both `.caption`, one line. The button's accessibility label is `Now playing: <title>`. It opens `NowPlayingView` in a `.sheet`. Then a play/pause icon button labelled "Play" or "Pause" for VoiceOver.
- `struct NowPlayingView: View`: a `NavigationStack` titled "Now Playing", `.inline`, with a "Done" toolbar button that dismisses. A `ScrollView` with: the title (`.title2`, bold), the show title (secondary), `player.problem` in red when set, a scrubber, transport buttons, and a destructive bordered button "Stop playback" that calls `player.stop()` and dismisses.
  Scrubber: when `player.durationMs` is known and above 0, a `Slider` from 0 to the length. While dragging show the dragged value from a `@State private var draft: Double?`, and call `player.seek(to: Int64)` only when editing ends, then set `draft` to nil. Accessibility label "Position", accessibility value `12:05 of 1:02:03`. Below it the position on the left and the length on the right, `.caption`, `.monospacedDigit()`. With an unknown length show only the position.
  Transport: an `HStack` with icon buttons "Back 15 seconds" (`gobackward.15`, `player.skip(by: -15_000)`), "Play" or "Pause" (large, `play.circle.fill` / `pause.circle.fill`), "Forward 30 seconds" (`goforward.30`, `player.skip(by: 30_000)`). Use `Label` with `.labelStyle(.iconOnly)` so VoiceOver reads them. While `player.isLoading` show a small `ProgressView("Loading…")` under them.
  If `player.current` becomes nil, dismiss.

## Changes
- `MessageBar.swift`: rename the current view body's bar to stay as it is, but put it in a `VStack(spacing: 8)` with `MiniPlayer()` under it, so every tab shows both.
- `EpisodeViews.swift`: in `EpisodeDetailView` replace `Text("Playing isn't ready yet.")` and its modifier with `PlayControl(episode:showTitle:isSaved:)`, where `isSaved` is `queue.status(of: episode.id) == .saved`. Put it above `DownloadControl`.
- `DownloadViews.swift`: when removing is confirmed and `player.current?.id == episodeId`, don't remove. Set `model.message` to the error `Stop playback of this episode first.`
- `ShowDetailView.swift`: before clearing downloads for an unfollow, if `player.current?.episode.showId == show.id`, set the error `Stop playback of this show first.` and stop.
