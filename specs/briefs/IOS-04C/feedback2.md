# Review of Retention.swift, round 1

The order, cutoff and protection rules are right. One defect in the body of `plan`:

- With `downloadedBeforeDays == nil`, `Int64(Int.max) * dayMs` overflows. Swift stops the app on overflow, so every call without an age limit crashes.
  nil means there is no age rule. Don't compute a limit for it and don't use a sentinel value.
- A very large day count must not crash either. Use `multipliedReportingOverflow(by:)`. If it overflows, no download is old enough.

Fix this with one EDIT block in `ios/RecallRules/Sources/RecallRules/Retention.swift`, or two if you need them. Change nothing else.
