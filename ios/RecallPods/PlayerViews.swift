import Foundation
import RecallLibrary
import SwiftUI

func clock(_ ms: Int64) -> String {
    let clamped = max(ms, 0)
    let totalSeconds = clamped / 1000
    let hours = totalSeconds / 3600
    let minutes = (totalSeconds % 3600) / 60
    let seconds = totalSeconds % 60
    if hours > 0 {
        return String(format: "%d:%02d:%02d", hours, minutes, seconds)
    }
    return String(format: "%d:%02d", minutes, seconds)
}

struct PlayControl: View {
    let episode: Episode
    let showTitle: String
    let isSaved: Bool

    @Environment(Player.self) private var player

    var body: some View {
        if player.current?.id == episode.id {
            Button {
                player.toggle()
            } label: {
                Label(player.isPlaying ? "Pause" : "Play",
                      systemImage: player.isPlaying ? "pause.fill" : "play.fill")
            }
            .buttonStyle(.borderedProminent)
        } else if isSaved {
            Button {
                player.play(episode, showTitle: showTitle)
            } label: {
                Label("Play", systemImage: "play.fill")
            }
            .buttonStyle(.borderedProminent)
        } else {
            VStack(alignment: .leading, spacing: 4) {
                Button {
                    player.play(episode, showTitle: showTitle, streaming: true)
                } label: {
                    Label("Play without downloading", systemImage: "play")
                }
                .buttonStyle(.bordered)
                Text("Uses your current connection, including mobile data.")
                    .font(.caption)
                    .foregroundStyle(Color.quietText)
            }
        }
    }
}

struct MiniPlayer: View {
    @Environment(Player.self) private var player
    @State private var showNowPlaying = false
    @Environment(\.dynamicTypeSize) private var textSize

    var body: some View {
        if let current = player.current {
            HStack {
                Button {
                    showNowPlaying = true
                } label: {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(current.episode.title)
                            .font(.subheadline)
                            .fontWeight(.bold)
                            .lineLimit(textSize.isAccessibilitySize ? 2 : 1)
                        if let problem = player.problem {
                            Text(problem)
                                .font(.caption)
                                .foregroundStyle(Color.warningText)
                        } else if !textSize.isAccessibilitySize { // leaves room for the page
                            Text(current.showTitle)
                                .font(.caption)
                                .foregroundStyle(Color.quietText)
                                .lineLimit(1)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Now playing: \(current.episode.title)")
                .accessibilityValue(player.problem ?? "")

                Button {
                    player.toggle()
                } label: {
                    Label(player.isPlaying ? "Pause" : "Play",
                          systemImage: player.isPlaying ? "pause.fill" : "play.fill")
                        .labelStyle(.iconOnly)
                        .font(.title2)
                        .easyToTap()
                }
                .buttonStyle(.borderless)
            }
            .padding()
            .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
            .padding(.horizontal)
            .sheet(isPresented: $showNowPlaying) {
                NowPlayingView()
            }
        }
    }
}

struct NowPlayingView: View {
    @Environment(Player.self) private var player
    @Environment(\.dismiss) private var dismiss
    @State private var draft: Double?

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    if let current = player.current {
                        Text(current.episode.title)
                            .font(.title2)
                            .fontWeight(.bold)
                        Text(current.showTitle)
                            .foregroundStyle(Color.quietText)
                        if let problem = player.problem {
                            Text(problem)
                                .foregroundStyle(Color.warningText)
                        }

                        scrubber

                        HStack(spacing: 40) {
                            Button {
                                player.skip(by: -15_000)
                            } label: {
                                Label("Back 15 seconds", systemImage: "gobackward.15")
                                    .labelStyle(.iconOnly)
                                    .easyToTap()
                            }

                            Button {
                                player.toggle()
                            } label: {
                                Label(player.isPlaying ? "Pause" : "Play",
                                      systemImage: player.isPlaying ? "pause.circle.fill" : "play.circle.fill")
                                    .labelStyle(.iconOnly)
                                    .font(.system(.largeTitle).weight(.bold))
                                    .imageScale(.large)
                                    .easyToTap()
                            }

                            Button {
                                player.skip(by: 30_000)
                            } label: {
                                Label("Forward 30 seconds", systemImage: "goforward.30")
                                    .labelStyle(.iconOnly)
                                    .easyToTap()
                            }
                        }
                        .font(.title)
                        .frame(maxWidth: .infinity)

                        if player.isLoading {
                            ProgressView("Loading…")
                                .frame(maxWidth: .infinity)
                        }

                        Button(role: .destructive) {
                            player.stop()
                            dismiss()
                        } label: {
                            Text("Stop playback").foregroundStyle(Color.warningText)
                        }
                        .buttonStyle(.bordered)
                    }
                }
                .padding()
            }
            .navigationTitle("Now Playing")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Done") { dismiss() }
                }
            }
            .onChange(of: player.current) { _, newValue in
                if newValue == nil {
                    dismiss()
                }
            }
        }
    }

    @ViewBuilder
    private var scrubber: some View {
        if let duration = player.durationMs, duration > 0 {
            let length = Double(duration)
            let shown = min(draft ?? Double(player.positionMs), length)

            Slider(value: Binding(get: { shown }, set: { draft = $0 }), in: 0...length) {
                Text("Position")
            } onEditingChanged: { isDragging in
                guard !isDragging, let chosen = draft else { return }
                player.seek(to: Int64(chosen))
                draft = nil
            }
            .accessibilityValue("\(clock(Int64(shown))) of \(clock(duration))")

            HStack {
                Text(clock(Int64(shown)))
                Spacer()
                Text(clock(duration))
            }
            .font(.caption)
            .monospacedDigit()
        } else {
            Text(clock(player.positionMs))
                .font(.caption)
                .monospacedDigit()
        }
    }
}
