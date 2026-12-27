import RecallLibrary
import SwiftUI

struct AddView: View {
    let model: LibraryModel
    @State private var feedURL = ""
    @FocusState private var isFocused: Bool

    var body: some View {
        Form {
            Section(
                header: Text(AppTab.add.emptyTitle),
                footer: Text(AppTab.add.emptyMessage)
            ) {
                TextField("Feed link", text: $feedURL, prompt: Text("https://"))
                    .accessibilityLabel("Feed link")
                    .keyboardType(.URL)
                    .textContentType(.URL)
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)
                    .submitLabel(.go)
                    .focused($isFocused)
                    .onSubmit { follow() }

                Button("Follow") { follow() }
                    .disabled(model.isBusy || feedURL.trimmingCharacters(in: .whitespaces).isEmpty)

                if model.isBusy {
                    ProgressView("Reading the feed…")
                }
            }
        }
        .navigationTitle(AppTab.add.title)
        .safeAreaInset(edge: .bottom) {
            MessageBar(model: model)
        }
    }

    private func follow() {
        isFocused = false
        Task {
            let result = await model.follow(feedURL)
            if result != nil {
                feedURL = ""
            }
        }
    }
}
