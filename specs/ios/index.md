---
okf_version: "0.2"
---

# Recall Pods for iOS

**In progress · 26 December 2026 · Android baseline `c8c1f57`.** In Simulator the app follows a feed, lists its episodes and keeps the library after a restart. It can't download or play yet. Nothing has run on an iPhone.
The [Android release](../product-spec.okf.md) keeps its current scope.

Build the iPhone player in **Swift and SwiftUI**. Kotlin Multiplatform (KMP) is optional.
[ADR-001 compares six approaches](./decisions/adr-001-shared-rules.okf.md). [ADR-006](./decisions/adr-006-swift-rules-first.okf.md) puts
Swift rules first and defers KMP until there is a reason for it. Both apps share test cases and a portable data format. Playback, storage, networking, scheduling, keys and UI stay native.

**What it takes.** The rules build on Windows or Linux, and hosted Mac runners build the app ([ADR-007](./decisions/adr-007-build-without-a-mac.okf.md)).
A Mac, an iPhone and an Apple developer account are still needed before the player can be approved.
Allow [7–14 engineering days for feasibility and 39–71 in total to a beta candidate](./build-plan.okf.md#capacity-and-dependencies).
Re-estimate after the first experiment. The proposal assumes iPhone first, iOS 17 or later, and no account or required AI service.
The main [differences from Android](./evidence-map.okf.md) are foreground file transfers, HTTPS-only model servers and deferred local inference.

| Milestone | What the listener can do | Decision before going further |
| --- | --- | --- |
| 01–04 · Feasibility | Run the same retention cases on Android and in Swift, and open an empty app in Simulator | Confirm that both apps choose the same episodes |
| 05–07 · Private player | Follow an RSS link, download on an allowed path, listen offline, resume and clean up | Test playback under lock, network changes and deletion races on a phone |
| 08–10 · Beta candidate | Find sources locally, optionally connect a server, review reports and export the library | Verify consent, cancellation, accessibility and recovery without any service |
| 11 · Distribution | Install a signed build after owner approval | Separate decisions for TestFlight and App Store submission |
| 12 · Optional local AI | Use a vetted on-device backend on capable phones | Require a separate device, licensing and privacy review |

**Start here.** The frontier model takes [the first work unit](./build-plan.okf.md#wu-01) after reading
[the module card](./module-context.okf.md) and [the orchestration workflow](./aidlc-workflow.okf.md).
The [Kotlin and Swift Qwen 4 briefs](../briefs/README.md#proposed-ios-tickets) are prepared for use after the tooling and empty targets work.

## Specifications

- [Product and acceptance criteria](./product-spec.okf.md) · [Android parity and evidence](./evidence-map.okf.md)
- [Solution design and reuse inventory](./solution-design.okf.md) · [Interfaces and outbound data](./interface-contract.okf.md) · [Storage and export](./data-schema.okf.md)
- [Work units and gates](./build-plan.okf.md) · [Test-first plan](./tdd-plan.okf.md) · [Test cases](./test-spec.okf.md)
- [Risks and exit conditions](./tech-debt.okf.md) · [Build, release and incident response](./live-ops.okf.md)
- Preparing a signed build: [setup steps](./release/signing-setup.okf.md) · [privacy answers and policy text](./release/privacy-answers.okf.md) · [checklist for testers](./release/tester-checklist.okf.md)

## Decisions

- [001 · Native SwiftUI and optional Kotlin Multiplatform](./decisions/adr-001-shared-rules.okf.md)
- [002 · Native media and conservative transfers](./decisions/adr-002-background-work.okf.md)
- [003 · Portable library and local storage](./decisions/adr-003-local-library.okf.md)
- [004 · Optional AI and explicit destinations](./decisions/adr-004-optional-ai.okf.md)
- [005 · Frontier review and replaceable Qwen workers](./decisions/adr-005-build-workers.okf.md)
- [006 · Swift rules first, Kotlin sharing later](./decisions/adr-006-swift-rules-first.okf.md) (accepted)
- [007 · Rules build anywhere, Apple builds run in CI](./decisions/adr-007-build-without-a-mac.okf.md) (accepted)
- [008 · A library package that tests without a Mac](./decisions/adr-008-library-package.okf.md) (accepted)
- [009 · Downloads run while the app is open](./decisions/adr-009-foreground-downloads.okf.md)
- [010 · One player that owns the loaded episode](./decisions/adr-010-one-player.okf.md)
- [011 · Ask before cleaning up](./decisions/adr-011-ask-before-cleanup.okf.md)
- [012 · Search saved text on the phone](./decisions/adr-012-search-on-the-phone.okf.md)
- [013 · Find podcasts in Apple's directory](./decisions/adr-013-apple-directory.okf.md)
- [014 · Answers from one chosen server](./decisions/adr-014-one-answer-server.okf.md)
- [015 · Summaries from the chosen server](./decisions/adr-015-saved-summaries.okf.md)
- [016 · Reports the listener sends](./decisions/adr-016-reviewed-reports.okf.md)
- [017 · Export the listener reviews](./decisions/adr-017-reviewed-export.okf.md)
- [018 · Signing only on request](./decisions/adr-018-signing-on-request.okf.md) (proposed)

Return to the [repository specs](../index.md).
