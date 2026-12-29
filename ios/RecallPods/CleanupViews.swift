import RecallLibrary
import SwiftUI

struct CleanupSection: View {
    let model: LibraryModel
    @Environment(Cleanup.self) private var cleanup
    @State private var review: Review?

    /// The files as they were when the listener opened the review. Later candidates must not join it unseen.
    private struct Review: Identifiable {
        let id = UUID()
        let files: [CleanupCandidate]
    }

    var body: some View {
        Section {
            if cleanup.candidates.isEmpty {
                Text("Nothing to clean up.")
                    .foregroundStyle(Color.quietText)
            } else {
                Button {
                    review = Review(files: cleanup.candidates)
                } label: {
                    VStack(alignment: .leading) {
                        Text("Review \(cleanup.candidates.count) download\(cleanup.candidates.count == 1 ? "" : "s")")
                        Text("\(totalBytes.formatted(.byteCount(style: .file))) can be freed")
                            .font(.caption)
                            .foregroundStyle(Color.quietText)
                    }
                }
                .disabled(cleanup.isBusy)
            }

            NavigationLink("Cleanup rules") {
                CleanupRules()
            }
            .sheet(item: $review) { CleanupReview(model: model, files: $0.files) } // here, because this row never disappears
        } header: {
            Text("Clean up").foregroundStyle(Color.quietText)
        } footer: {
            Text(cleanup.settings.automatic
                 ? "Downloads that match your rules are removed when you open the app."
                 : "Nothing is removed until you approve it.").foregroundStyle(Color.quietText)
        }
    }

    private var totalBytes: Int64 {
        cleanup.candidates.reduce(Int64(0)) { $0 + $1.bytes }
    }
}

struct CleanupReview: View {
    let model: LibraryModel
    let files: [CleanupCandidate]
    @Environment(Cleanup.self) private var cleanup
    @Environment(\.dismiss) private var dismiss
    @State private var unchecked: Set<Int64> = []

    var body: some View {
        NavigationStack {
            List {
                Section {
                    ForEach(files) { file in
                        Button {
                            toggle(file.id)
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: unchecked.contains(file.id) ? "circle" : "checkmark.circle.fill")
                                    .foregroundStyle(.tint)
                                VStack(alignment: .leading) {
                                    Text(file.title)
                                        .font(.headline)
                                    Text("\(file.showTitle) · \(file.reason) · \(file.bytes.formatted(.byteCount(style: .file)))")
                                        .font(.caption)
                                        .foregroundStyle(Color.quietText)
                                }
                                Spacer(minLength: 0)
                            }
                            .contentShape(Rectangle()) // the whole row reacts
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(unchecked.contains(file.id) ? [] : .isSelected)
                    }
                } footer: {
                    Text("Protected episodes and the one in the player stay. Removed episodes keep their notes and your place, and don't download again unless you ask.").foregroundStyle(Color.quietText)
                }
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Remove \(ticked.count)", role: .destructive) {
                        Task {
                            let result = await cleanup.remove(ticked)
                            model.message = LibraryModel.Message(text: result.message, isError: result.failed > 0)
                            dismiss()
                        }
                    }
                    .disabled(ticked.isEmpty || cleanup.isBusy)
                }
            }
            .navigationTitle("Review cleanup")
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    private var ticked: [CleanupCandidate] {
        files.filter { !unchecked.contains($0.id) }
    }

    private func toggle(_ id: Int64) {
        if unchecked.contains(id) {
            unchecked.remove(id)
        } else {
            unchecked.insert(id)
        }
    }
}

struct CleanupRules: View {
    @Environment(Cleanup.self) private var cleanup
    @State private var confirmAutomatic = false

    var body: some View {
        Form {
            Section {
                Toggle("Clean up automatically", isOn: Binding(
                    get: { cleanup.settings.automatic },
                    set: { newValue in
                        if newValue {
                            confirmAutomatic = true
                        } else {
                            var copy = cleanup.settings
                            copy.automatic = false
                            Task { await cleanup.set(copy) }
                        }
                    }
                ))
            } footer: {
                Text("Off: you review what is removed.").foregroundStyle(Color.quietText)
            }

            Section {
                Toggle("Played episodes", isOn: Binding(
                    get: { cleanup.settings.deletePlayed },
                    set: { newValue in
                        var copy = cleanup.settings
                        copy.deletePlayed = newValue
                        Task { await cleanup.set(copy) }
                    }
                ))

                if cleanup.settings.deletePlayed {
                    Picker("After", selection: Binding(
                        get: { cleanup.settings.playedAfterDays },
                        set: { newValue in
                            var copy = cleanup.settings
                            copy.playedAfterDays = newValue
                            Task { await cleanup.set(copy) }
                        }
                    )) {
                        Text("1 day").tag(1)
                        Text("7 days").tag(7)
                        Text("30 days").tag(30)
                    }
                    .tint(Color.quietText)
                }

                VStack(alignment: .leading) {
                    Toggle("Beyond the newest episodes", isOn: Binding(
                        get: { cleanup.settings.deleteOutsideLatest },
                        set: { newValue in
                            var copy = cleanup.settings
                            copy.deleteOutsideLatest = newValue
                            Task { await cleanup.set(copy) }
                        }
                    ))
                    Text("Also removes older episodes you downloaded yourself.")
                        .font(.caption)
                        .foregroundStyle(Color.quietText)
                }

                Picker("Downloaded long ago", selection: Binding(
                    get: { cleanup.settings.downloadedBeforeDays },
                    set: { newValue in
                        var copy = cleanup.settings
                        copy.downloadedBeforeDays = newValue
                        Task { await cleanup.set(copy) }
                    }
                )) {
                    Text("Never").tag(nil as Int?)
                    Text("7 days").tag(7 as Int?)
                    Text("30 days").tag(30 as Int?)
                    Text("90 days").tag(90 as Int?)
                }
                .tint(Color.quietText)
            } header: {
                Text("What to remove").foregroundStyle(Color.quietText)
            } footer: {
                Text("An episode matches when any rule fits. Changing a rule doesn't remove anything by itself.").foregroundStyle(Color.quietText)
            }
        }
        .navigationTitle("Cleanup rules")
        .navigationBarTitleDisplayMode(.inline)
        .confirmationDialog(
            "Clean up without asking?",
            isPresented: $confirmAutomatic,
            titleVisibility: .visible
        ) {
            Button("Turn on") {
                var copy = cleanup.settings
                copy.automatic = true
                Task { await cleanup.set(copy) }
            }
        } message: {
            Text("Downloads that match your rules will be removed each time you open the app.")
        }
    }
}
