import RecallLibrary
import SwiftUI

/// What every tab shows above the tab bar: the last message and the loaded episode.
struct MessageBar: View {
    let model: LibraryModel

    var body: some View {
        VStack(spacing: 8) {
            if let message = model.message {
                HStack {
                    Image(systemName: message.isError ? "exclamationmark.triangle" : "checkmark.circle")
                    Text(message.text)
                    Spacer()
                    Button {
                        model.message = nil
                    } label: {
                        Label("Dismiss", systemImage: "xmark").labelStyle(.iconOnly).easyToTap()
                    }
                    .buttonStyle(.borderless)
                }
                .padding()
                .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
                .padding(.horizontal)
            }
            MiniPlayer()
        }
        .padding(.bottom, 8)
    }
}
