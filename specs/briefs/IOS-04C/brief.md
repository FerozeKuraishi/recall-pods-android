# IOS-04C, step 3 · Retention in Swift

Replace one file: `ios/RecallRules/Sources/RecallRules/Retention.swift`. Return it as a complete FILE block. Don't change any other file.
The Android version, `Retention.kt`, is shown below and is the behavior to match. The Swift test and shared cases are read-only.

- Keep every public type, property, initializer, default and function signature in the current Swift file. Only write the body of `plan`, plus private helpers if you need them.
- No imports. Swift standard library only. No force unwraps.
- Sort newest first by `pubTs`, then by higher `id`. Take the newest N **before** filtering. Never look further back to fill a gap.
- `delete` keeps the order of the input list. `download` is newest first.
- A nil time never counts as old. Grace and age limits are inclusive (`>=`).
- `keepLatest` below zero, other than `allEpisodes`, means zero. `downloadedBeforeDays` below 1 means 1.
