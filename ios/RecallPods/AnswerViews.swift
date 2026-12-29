import RecallLibrary
import SwiftUI

/// The answer above the search results. Absent while AI is off.
struct AnswerSection: View {
    let hits: [SearchHit]
    /// Set when the listener wants to report the answer.
    @Binding var report: ReportDraft?
    @Environment(Search.self) private var search
    @Environment(Answers.self) private var answers
    @Environment(AnswerConnection.self) private var connection

    var body: some View {
        switch connection.state {
        case .off:
            EmptyView()
        case .keyMissing(let choice):
            Section(header: Text("Answer").foregroundStyle(Color.quietText)) {
                Text(AnswerWording.message(.keyMissing, server: choice.address.label))
                    .foregroundStyle(Color.quietText)
            }
        case .on(let choice):
            Section {
                content(server: choice.address.label)
            } header: {
                Text("Answer").foregroundStyle(Color.quietText)
            } footer: {
                footer(server: choice.address.label).foregroundStyle(Color.quietText)
            }
            .onChange(of: answers.state) { _, new in
                if case .done = new { AccessibilityNotification.Announcement("The answer is ready").post() }
            }
        }
    }

    @ViewBuilder
    private func content(server: String) -> some View {
        switch answers.state {
        case .idle:
            Button("Write an answer") { write() }
        case .waiting:
            ProgressView("Waiting for \(server)…")
            stopButton
        case .writing(let text):
            Text(text)
            stopButton
        case .done(let text):
            Text(text)
                .textSelection(.enabled)
            Button("Report this answer") { report = ReportDraft(kind: .answer, output: text, model: answers.model) }
        case .stopped:
            Text("Stopped. Nothing was kept.")
                .foregroundStyle(Color.quietText)
            Button("Try again") { write() }
        case .failed(let problem):
            Text(AnswerWording.message(problem, server: server))
                .foregroundStyle(Color.quietText)
            Button("Try again") { write() }
        }
    }

    private var stopButton: some View {
        Button("Stop", role: .cancel) { answers.stop() }
    }

    private func footer(server: String) -> Text {
        switch answers.state {
        case .waiting, .writing: Text("Written by AI. It can be wrong.")
        case .done: Text("Written by AI from the numbered passages below. It can be wrong, so check them.")
        case .idle, .stopped, .failed: Text("Sends your question, and the text around these passages with their episode titles, to \(server).")
        }
    }

    /// The question that was searched, because the text field can hold something else by now.
    private func write() { answers.write(search.question, from: hits) }
}

/// Connects the one server that writes answers, or turns AI off.
struct AnswerSettingsView: View {
    @Environment(AnswerConnection.self) private var connection
    @State private var address = ""
    @State private var key = ""
    @State private var isWorking = false
    @FocusState private var focus: Field?

    private enum Field { case address, key }

    var body: some View {
        Form {
            Section {
                switch connection.state {
                case .off:
                    Text("AI answers are off")
                        .font(.headline)
                case .on(let choice), .keyMissing(let choice):
                    LabeledContent("Server", value: choice.address.label)
                    LabeledContent("Model", value: choice.model)
                    if case .keyMissing = connection.state {
                        Text(AnswerWording.message(.keyMissing, server: choice.address.label))
                            .foregroundStyle(Color.quietText)
                    }
                    Button("Turn off AI answers", role: .destructive) { change { await connection.turnOff() } }
                        .foregroundStyle(Color.warningText)
                        .disabled(isWorking)
                }
            } footer: {
                Text("Search works without AI. If you connect a server, it can write an answer from the passages that a search found, or a summary of an episode.").foregroundStyle(Color.quietText)
            }

            Section {
                TextField("Server address", text: $address, prompt: Text("https://"))
                    .accessibilityLabel("Server address")
                    .keyboardType(.URL)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .submitLabel(.next)
                    .focused($focus, equals: .address)
                    .onSubmit { focus = .key }
                SecureField("Key, if it needs one", text: $key)
                    .accessibilityLabel("Server key")
                    .textContentType(.oneTimeCode) // keeps iOS from offering to save it as a password
                    .submitLabel(.go)
                    .focused($focus, equals: .key)
                    .onSubmit { check() }
                Button("Check server") { check() }
                    .disabled(address.trimmingCharacters(in: .whitespaces).isEmpty || connection.check == .checking || isWorking)
            } header: {
                Text(connection.state == .off ? "Connect a server" : "Use another server").foregroundStyle(Color.quietText)
            } footer: {
                Text("Any server with the common chat interface works, such as Ollama. It needs https, also at home. The key stays in this iPhone's Keychain and goes only to this address.").foregroundStyle(Color.quietText)
            }

            result
        }
        .navigationTitle("AI answers")
        .navigationBarTitleDisplayMode(.inline)
        .onChange(of: address) { connection.dropCheck() }
        .onChange(of: key) { connection.dropCheck() }
        .onDisappear { connection.dropCheck() }
    }

    @ViewBuilder
    private var result: some View {
        switch connection.check {
        case .idle:
            EmptyView()
        case .checking:
            ProgressView("Asking for its models…")
        case .models(let models) where models.isEmpty:
            note("The server answered, but it has no model that can write.")
        case .models(let models):
            Section {
                ForEach(models, id: \.self) { model in
                    Button("Use \(model)") {
                        change {
                            await connection.turnOn(model: model)
                            if connection.check != .notSaved { (address, key) = ("", "") }
                        }
                    }
                    .disabled(isWorking)
                }
            } header: {
                Text("Choose a model").foregroundStyle(Color.quietText)
            } footer: {
                Text("This turns AI answers on. Each time you tap Write an answer, the server receives your question, up to five passages from transcripts or show notes, and their episode titles. Each time you tap Write a summary, it receives that episode's title and up to six parts of its transcript or show notes. Its owner can read them. Audio and links are never sent.").foregroundStyle(Color.quietText)
            }
        case .badKey:
            note("That key can't be used. It may not contain spaces or special letters.")
        case .badAddress(let problem):
            note(message(problem))
        case .failed(let problem):
            note(AnswerWording.message(problem, server: "The server"))
        case .notSaved:
            note("That couldn't be saved. Try again.")
        }
    }

    private func note(_ text: String) -> some View {
        Text(text).foregroundStyle(Color.quietText)
    }

    private func check() {
        focus = nil
        guard !isWorking else { return }
        Task { await connection.check(address: address, key: key) }
    }

    private func change(_ work: @escaping @MainActor () async -> Void) {
        isWorking = true
        Task {
            await work()
            isWorking = false
        }
    }

    private func message(_ problem: ServerAddressError) -> String {
        switch problem {
        case .empty: "Enter the server's address."
        case .notSecure: "The address must start with https://. This app doesn't send your questions over an open connection."
        case .invalid: "That address isn't valid."
        case .hasPassword: "Remove the name or password from the address. Use the key field."
        case .hasExtra: "Remove everything after ? or # from the address."
        }
    }
}

/// Wording for the screens. Server text is never shown, because it can repeat private words.
enum AnswerWording {
    static func message(_ problem: AnswerError, server: String) -> String {
        switch problem {
        case .refused: "\(server) refused the key. Check it under AI answers."
        case .notFound: "\(server) doesn't know this model or address. Check it under AI answers."
        case .busy: "\(server) is busy. Try again in a minute."
        case .status(let code): "\(server) answered with an error (HTTP \(code))."
        case .redirected: "\(server) sent the app to another address, so nothing more was sent. Enter that address yourself if you trust it."
        case .unreachable: "\(server) couldn't be reached over a secure connection. At home, also check that Recall Pods may use the local network in Settings."
        case .unreadable: "\(server) sent something that isn't an answer."
        case .incomplete: "The answer was cut short, so it isn't shown."
        case .empty: "\(server) sent an empty answer."
        case .keyMissing: "The key for this server is no longer on this iPhone. Connect the server again under AI answers."
        case .outdated: "The text of an episode has changed. Search again."
        case .notSaved: "That couldn't be saved. Check that this iPhone has free space, then try again."
        }
    }
}
