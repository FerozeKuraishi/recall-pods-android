import RecallLibrary
import SwiftUI
import UniformTypeIdentifiers

/// The finished file, only in memory. iOS writes it where the listener chooses.
struct ExportFile: FileDocument {
    static let readableContentTypes = [UTType.json]
    let data: Data

    init(data: Data) { self.data = data }
    init(configuration: ReadConfiguration) throws { data = configuration.file.regularFileContents ?? Data() }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper { FileWrapper(regularFileWithContents: data) }
}

/// The listener picks the shows and sees what the file holds before it is saved (IOS-ADR-017).
struct ExportView: View {
    let model: LibraryModel
    @Environment(LibraryExport.self) private var export
    @Environment(\.dismiss) private var dismiss
    @State private var file: ExportFile?
    @State private var isSaving = false
    @State private var savedShows = 0
    @State private var problem: String?

    var body: some View {
        NavigationStack {
            List {
                if let problem = problem ?? (export.hasFailed ? "The library couldn't be read. Try again." : nil) {
                    Label(problem, systemImage: "exclamationmark.triangle")
                }
                Section {
                    ForEach(export.shows) { row($0) }
                } header: {
                    Text("Choose what to export").foregroundStyle(Color.quietText)
                } footer: {
                    Text("Private feeds can have a personal key in their address. Recall Pods looks for them, but can miss one.").foregroundStyle(Color.quietText)
                }
                Section(header: Text("In the file").foregroundStyle(Color.quietText)) {
                    Text("Feed addresses, titles and episode IDs, what you played and where you stopped, protected episodes, saved summaries, and your download and cleanup choices.")
                    Text("Anyone who can open the file can read it.")
                        .bold()
                }
                Section(header: Text("Not in the file").foregroundStyle(Color.quietText)) {
                    Text("Audio, transcripts, your AI server and its key. Recall Pods can't import the file yet, but other programs can read it.")
                }
            }
            .navigationTitle("Export library")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save file") { Task { await prepare() } }
                        .disabled(export.picked.isEmpty)
                }
            }
            .task { await export.load() }
            .fileExporter(isPresented: $isSaving, document: file, contentTypes: [.json], defaultFilename: name) { result in
                file = nil
                switch result {
                case .success:
                    model.message = LibraryModel.Message(text: "Saved \(savedShows) show\(savedShows == 1 ? "" : "s") to a file.", isError: false)
                    dismiss()
                case .failure:
                    show("The file couldn't be saved. Try another place.")
                }
            } onCancellation: {
                file = nil
            }
        }
    }

    private var name: String { "Recall Pods library \(Date.now.formatted(.iso8601.year().month().day()))" }

    private func prepare() async {
        problem = nil
        savedShows = export.picked.count
        guard let data = await export.file() else { return }
        file = ExportFile(data: data)
        isSaving = true
    }

    private func show(_ text: String) {
        problem = text
        AccessibilityNotification.Announcement(text).post()
    }

    private func row(_ show: ExportShow) -> some View {
        let isPicked = export.picked.contains(show.id)
        return Button { export.toggle(show.id) } label: {
            HStack(spacing: 12) {
                Image(systemName: isPicked ? "checkmark.circle.fill" : "circle")
                    .foregroundStyle(.tint)
                    .accessibilityHidden(true)
                VStack(alignment: .leading) {
                    Text(show.title)
                        .font(.headline)
                    Text(details(show))
                        .font(.caption)
                        .foregroundStyle(Color.quietText)
                    if let warning = warning(show) {
                        Text(warning)
                            .font(.caption)
                    }
                }
                Spacer(minLength: 0)
            }
            .contentShape(Rectangle()) // the whole row reacts
        }
        .buttonStyle(.plain)
        .disabled(show.check == .hasPassword)
        .accessibilityAddTraits(isPicked ? .isSelected : [])
    }

    private func details(_ show: ExportShow) -> String {
        "\(show.episodes) episode\(show.episodes == 1 ? "" : "s") · \(show.summaries) summar\(show.summaries == 1 ? "y" : "ies")"
    }

    private func warning(_ show: ExportShow) -> String? {
        switch show.check {
        case .hasPassword: "Can't be exported: its address holds a password."
        case .mayBePrivate: "This feed may be private: its address seems to hold a personal key."
        case .ready where show.leftOut > 0:
            show.leftOut == 1 ? "1 episode is left out, because its ID holds a password." : "\(show.leftOut) episodes are left out, because their IDs hold a password."
        case .ready: nil
        }
    }
}
