# IOS-09F · Report text

Replace `ios/RecallLibrary/Sources/RecallLibrary/AnswerReport.swift` with one complete FILE block. It holds stubs now. Keep every name, signature and comment. Import only `Foundation`. Swift 6 mode, must also build on Linux.
`AiReport` in `AiReport.kt` is the Android rule. Give the same results. `PromptBudget.takeUnits` in `AnswerText.swift` cuts text to a number of UTF-16 units. Use it, don't write it again.

## Rules
- `note`: `trimmingCharacters(in: .whitespacesAndNewlines)`, then at most 1000 UTF-16 units. `output`: at most 4000 UTF-16 units, not trimmed. Both are cut once, in `init`.
- `fields`: exactly the six keys of Android's `fields()`. `reason` is the raw value.
- `subject` and `body`: exactly Android's `toEmailSubject()` and `toEmailBody()`. Lines end in `\n`. The body doesn't end with an extra line.
- `mailto(_ address:)`: nil when the address, without spaces around it, has no text on both sides of a single `@`. Otherwise `mailto:<address>?subject=<subject>&body=<body>`.
  Percent-encode everything except ASCII letters, digits and `-._~` in subject and body, so `&`, `+`, `#` and `?` can't end or change a value. In the address also leave `@` as it is. Write each line end of the body as `%0D%0A`.
