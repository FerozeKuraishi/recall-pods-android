import RecallLibrary
import SwiftUI

struct MessageBar: View {
    let model: LibraryModel

    var body: some View {
        if let message = model.message {
            HStack {
                Image(systemName: message.isError ? "exclamationmark.triangle" : "checkmark.circle")
                Text(message.text)
                Spacer()
                Button {
                    model.message = nil
                } label: {
                    Label("Dismiss", systemImage: "xmark").labelStyle(.iconOnly)
                }
                .buttonStyle(.borderless)
            }
            .padding()
            .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
            .padding(.horizontal)
        }
    }
}
