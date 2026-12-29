import RecallLibrary
import SwiftUI

/// The summary on an episode's page. Absent while AI is off and nothing was saved.
struct SummarySection: View {
    let episodeId: Int64
    @Environment(Summaries.self) private var summaries
    @Environment(AnswerConnection.self) private var connection
    @State private var report: ReportDraft?

    private var page: Summaries.Page? { summaries.pages[episodeId] }
    private var state: Summaries.State { summaries.state(of: episodeId) }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let page, page.saved != nil || connection.state != .off {
                Text("Summary")
                    .font(.headline)
                    .accessibilityAddTraits(.isHeader)
                if let text = newText ?? page.saved {
                    Text(text)
                        .textSelection(.enabled)
                    note("Written by AI. It can be wrong.")
                    if newText == nil {
                        Button("Report this summary") { report = ReportDraft(kind: .summary, output: text, model: page.model) }
                            .buttonStyle(.bordered)
                    }
                }
                switch connection.state {
                case .off:
                    EmptyView()
                case .keyMissing(let choice):
                    note(SummaryWording.message(.keyMissing, server: choice.address.label))
                case .on(let choice):
                    controls(page, server: choice.address.label)
                }
            }
        }
        .sheet(item: $report) { ReportView(draft: $0) }
        .task(id: episodeId) { await summaries.load(episodeId) }
        .onChange(of: page) { old, new in
            // The first change only opens the page.
            if old != nil, let saved = new?.saved, saved != old?.saved { AccessibilityNotification.Announcement("The summary is ready").post() }
        }
    }

    /// What has arrived so far. The saved summary comes back when this doesn't finish.
    private var newText: String? {
        if case .writing(let text) = state { text } else { nil }
    }

    @ViewBuilder
    private func controls(_ page: Summaries.Page, server: String) -> some View {
        switch state {
        case .waiting:
            ProgressView("Waiting for \(server)…")
            stopButton
        case .reading(let part, let count):
            ProgressView("Reading part \(part) of \(count)…")
            stopButton
        case .writing:
            stopButton
        case .idle:
            writeButton(page, server: server)
        case .stopped:
            note("Stopped. Nothing was saved.")
            writeButton(page, server: server)
        case .failed(let problem):
            note(SummaryWording.message(problem, server: server))
            writeButton(page, server: server)
        }
    }

    private var stopButton: some View {
        Button("Stop", role: .cancel) { summaries.stop() }
            .buttonStyle(.bordered)
    }

    @ViewBuilder
    private func writeButton(_ page: Summaries.Page, server: String) -> some View {
        switch page.source {
        case .none:
            note("This episode has no transcript or show notes to summarize.")
        case .transcript, .showNotes:
            Button(page.saved == nil ? "Write a summary" : "Write it again") { summaries.write(episodeId) }
                .buttonStyle(.bordered)
            note(page.source == .transcript
                ? "Sends this episode's title and transcript to \(server)."
                : "Sends this episode's title and show notes to \(server). It has no transcript.")
        }
    }

    private func note(_ text: String) -> some View {
        Text(text)
            .font(.caption)
            .foregroundStyle(Color.quietText)
    }
}

/// As for answers, except where the listener reads about a summary.
enum SummaryWording {
    static func message(_ problem: AnswerError, server: String) -> String {
        switch problem {
        case .incomplete: "The summary was cut short, so it wasn't saved."
        case .empty: "\(server) sent an empty summary."
        case .unreadable: "\(server) sent something that isn't a summary."
        case .outdated: "This episode's text has changed. Try again."
        default: AnswerWording.message(problem, server: server)
        }
    }
}
