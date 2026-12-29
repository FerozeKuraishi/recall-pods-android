import SwiftUI

extension Color {
    /// For less important text. The system's own grey and red are too pale for small text (IOS-AC-12.2).
    static let quietText = Color("Quiet")
    /// For problems, and for buttons that remove something.
    static let warningText = Color("Warning")
}

extension View {
    /// At large text sizes a page that is normally centred can be taller than the screen.
    func scrollsWhenTooTall() -> some View {
        ViewThatFits(in: .vertical) {
            fixedSize(horizontal: false, vertical: true)
            ScrollView { self }
        }
    }

    /// An icon that is easy to hit. Apple asks for at least 44 by 44 points.
    func easyToTap() -> some View {
        frame(minWidth: 44, minHeight: 44).contentShape(Rectangle())
    }
}

/// The filled button of a page. In dark mode the accent colour is pale, so its text has to be dark.
struct MainButtonStyle: PrimitiveButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        Button(role: configuration.role, action: configuration.trigger) {
            configuration.label.foregroundStyle(Color(.systemBackground))
        }
        .buttonStyle(.borderedProminent)
    }
}
