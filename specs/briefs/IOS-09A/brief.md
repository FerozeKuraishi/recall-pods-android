# IOS-09A · Prompts and reply cleaning

Replace `ios/RecallLibrary/Sources/RecallLibrary/AnswerText.swift` with one complete FILE block. It holds stubs now. Keep every name, signature and comment. `import Foundation` only. Swift 6 mode, must also build on Linux.
`PromptBudget.kt`, `Ask` in `Features.kt` and `cleanModelOutput` in `LlmBackend.kt` are the Android rules. Give the same results.

## Traps between Kotlin and Swift
- Kotlin lengths are UTF-16 units. Swift `count` is not. Go through `unicodeScalars` and add up `scalar.utf16.count`.
- A Kotlin code point is a Swift `Unicode.Scalar`. `"\r\n"` and an emoji with modifiers are one Swift `Character`, so never cut or count by `Character`.
- `NSRegularExpression` may be a `static let`. A Swift `Regex` may not, because it isn't Sendable.

## Rules
- `estimateTokens`: a third of a token below 0x80, one token below 0x800, otherwise two. Round the sum up.
- `takeTokens` and `takeUnits`: the longest start that fits, whole scalars only.
- `plan`: as Android's `planPrompt`. Question cut to a fifth of the context after trimming whitespace and newlines at both ends. Use as many passages as get at least 48 tokens each, always at least one when there are any.
- `prompt`: exactly Android's text from `buildPrompt`.
- `clean`: as `cleanModelOutput`, ignoring case, for `<think>` and `<thought>`. Hide a block that hasn't ended yet.
