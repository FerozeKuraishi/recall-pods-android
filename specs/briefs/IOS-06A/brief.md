# IOS-06A, step 2 · The network rule in Swift

Replace one file: `ios/RecallRules/Sources/RecallRules/Network.swift`. Return it as a complete FILE block. Don't change any other file.
Keep every public name, signature and comment in the stub. The tests are read-only. No imports, no force unwraps.

- `NetworkRule.decide`: nil or unusable facts → `.waitForConnection`. Then, when `wifiOnly` is false → `.allowed`.
  Otherwise `.allowed` only for wifi with no cellular, wired or other transport, and neither expensive nor constrained. Everything else → `.waitForWifi`.
- `TransferGate.isDue(now:)`: true the first time, when at least `everyMs` has passed since the last time it was true, or when the clock moved backwards.
  When it returns true, remember `now`. The subtraction must not overflow: use `subtractingReportingOverflow` and treat overflow as due.
