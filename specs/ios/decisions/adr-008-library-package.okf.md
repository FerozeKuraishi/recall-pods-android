---
type: decision
title: "Recall Pods for iOS — IOS-ADR-008 · A library package that tests without a Mac"
description: "Put feed reading, the saved library and follow logic in a Swift package, take feeds over https only, and give UI tests a debug-only sample feed."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "accepted"
  decision_id: "IOS-ADR-008"
  date: "2026-12-26"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-26T20:00:00Z"
sources:
  - resource: "./adr-003-local-library.okf.md"
    description: "SQLite storage"
  - resource: "./adr-007-build-without-a-mac.okf.md"
    description: "Build hosts"
  - resource: "../interface-contract.okf.md"
    description: "Outbound rules"
---

# IOS-ADR-008 · A library package that tests without a Mac

**Accepted** on 26 December 2026 for [IOS-WU-05](../build-plan.okf.md#wu-05). Hosted Macs queue and sometimes fail to start, so as much as possible should be tested in Docker.

## Decision

1. **A second package, `ios/RecallLibrary/`,** holds the feed parser, feed download, SQLite store and the model behind the screens. It may use Foundation and SQLite, but no SwiftUI or UIKit. `RecallRules` still imports nothing. The app target keeps the views and chooses the private folder.
2. **Call SQLite's C API directly.** Apple ships it, Linux has the same library, and the store needs about ten statements. This adds no third-party dependency.
3. **Latest uses the retention rule.** Android repeats the newest-N cutoff in SQL. The iPhone asks `Retention.plan`, so there is one copy of the rule to test.
4. **Create a table when its feature arrives.** Version 1 has shows, episodes and ID counters. Chunks, transfers and settings come with later migrations.
5. **Feeds use https only.** A pasted `http://`, `feed://` or bare address is tried as https. Redirects may not leave https, and stop after five. Links containing a user name or password are refused for now.
6. **UI tests use a sample feed compiled only into debug builds.** The [interface contract](../interface-contract.okf.md#outbound) keeps interception in test targets, but a UI test can't reach inside the app. CI fails if the sample's marker is found in the release build.

## Consequences

- An http-only feed can't be followed on iPhone. iOS blocks these by default, and the message says so.
- Linux uses a different build of URLSession. The hosted Mac runs the same package tests to catch differences.
- The app writes no log yet, so nothing private can reach one. The event sink arrives with [IOS-WU-10](../build-plan.okf.md#wu-10).
