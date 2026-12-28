# IOS-09E · Summary parts and prompts

Replace `ios/RecallLibrary/Sources/RecallLibrary/SummaryText.swift` with one complete FILE block. It holds stubs now. Keep every name, signature and comment. No imports are needed except `Foundation`. Swift 6 mode, must also build on Linux.
`Summarizer` in `Features.kt` and `split` in `PromptBudget.kt` are the Android rules. Give the same results. `PromptBudget` in `AnswerText.swift` already has `estimateTokens`, `takeTokens`, `takeUnits`, `replyTokens`, `formatTokens` and `minPieceTokens`. Use them, don't write them again.

## Traps between Kotlin and Swift
- Kotlin lengths are UTF-16 units. Swift `count` is not.
- Never cut or count by `Character`. Work on `text.unicodeScalars` and move a `String.Index` forward.
- Don't copy the rest of the text for every piece. A transcript can have a million letters.
- `String.trim()` is `trimmingCharacters(in: .whitespacesAndNewlines)`.

## Rules
- `system`: exactly Android's `SYSTEM`.
- `split`: pieces in order that join back to exactly the text. Each has at most `maxUnits` UTF-16 units and `maxTokens` estimated tokens. Empty text gives no pieces. If not even one scalar fits, that piece is one scalar.
- `prompt`: exactly Android's `chunkPrompt`, with the title cut to 40 tokens.
- `parts`: as `planWindows`, with the limits of `windowCharsForContext` and `windowTokensFor`. At most six, picked as Android picks them.
- `joinPrompt`: exactly Android's `mergePrompt`.
