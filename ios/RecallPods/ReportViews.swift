import RecallLibrary
import SwiftUI
import UIKit

/// The AI text as it was when the listener tapped Report. The screen behind can change meanwhile.
struct ReportDraft: Identifiable {
    let id = UUID()
    let kind: AnswerReport.Kind
    let output: String
    let model: String?
}

/// Shows a whole report, which the listener then emails, shares or copies. The app itself sends nothing (IOS-ADR-016).
struct ReportView: View {
    let draft: ReportDraft
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @State private var reason: ReportReason?
    @State private var note = ""
    @State private var result: String?

    private static let supportAddress = info("RecallSupportEmail")

    private static func info(_ key: String) -> String { Bundle.main.object(forInfoDictionaryKey: key) as? String ?? "" }

    private var report: AnswerReport? {
        reason.map {
            AnswerReport(kind: draft.kind, reason: $0, note: note, output: draft.output,
                         model: draft.model ?? "Not recorded", appVersion: Self.info("CFBundleShortVersionString"))
        }
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    ForEach(ReportReason.allCases, id: \.self) { reasonRow($0) }
                } header: {
                    Text("What is wrong?").foregroundStyle(Color.quietText)
                } footer: {
                    Text("Your question isn't added, but the AI text can repeat parts of it.").foregroundStyle(Color.quietText)
                }
                Section {
                    TextField("Anything else? (optional)", text: $note, axis: .vertical)
                        .accessibilityLabel("Anything else? (optional)")
                        .lineLimit(1...5)
                }
                if let report {
                    Section(header: Text("The whole report").foregroundStyle(Color.quietText)) {
                        Text(report.subject)
                            .font(.subheadline.bold())
                        Text(report.body)
                            .font(.footnote)
                            .textSelection(.enabled)
                    }
                    actions(report)
                } else {
                    Text("Choose a reason to see the report.")
                        .foregroundStyle(Color.quietText)
                }
            }
            .scrollDismissesKeyboard(.immediately)
            .navigationTitle("Report AI text")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
            }
            .onChange(of: report) { result = nil }
        }
    }

    private func reasonRow(_ one: ReportReason) -> some View {
        Button { reason = one } label: {
            HStack {
                Text(one.label)
                    .foregroundStyle(Color.primary)
                Spacer()
                if reason == one {
                    Image(systemName: "checkmark")
                        .accessibilityHidden(true)
                }
            }
            .contentShape(Rectangle())
        }
        .accessibilityAddTraits(reason == one ? .isSelected : [])
    }

    private func actions(_ report: AnswerReport) -> some View {
        Section {
            if let draftLink = report.mailto(Self.supportAddress) {
                Button("Email report", systemImage: "envelope") {
                    openURL(draftLink) { isOpen in
                        show(isOpen ? "Your email app has the report. It is sent only when you send that email."
                            : "No email app opened. Share or copy the report instead.")
                    }
                }
            }
            ShareLink("Share report", item: report.body, subject: Text(report.subject))
            Button("Copy report", systemImage: "doc.on.doc") {
                UIPasteboard.general.string = report.body
                show("Copied. Nothing is sent until you send it yourself.")
            }
            if let result {
                Text(result)
                    .foregroundStyle(Color.quietText)
            }
        } footer: {
            if report.mailto(Self.supportAddress) != nil {
                Text("Email goes to \(Self.supportAddress).").foregroundStyle(Color.quietText)
            }
        }
    }

    private func show(_ text: String) {
        result = text
        AccessibilityNotification.Announcement(text).post()
    }
}
