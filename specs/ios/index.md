---
okf_version: "0.2"
---

# Recall Pods for iOS

**Proposal · 26 December 2026 · Android baseline `c8c1f57`.** No iOS target, shared module or device results exist yet.
The [Android release](../product-spec.okf.md) keeps its current scope.

Build the iPhone player in **Swift and SwiftUI**. Kotlin Multiplatform (KMP) is optional.
[ADR-001 compares six approaches](./decisions/adr-001-shared-rules.okf.md). It recommends testing KMP on episode retention
against a native Swift baseline. Keep Swift rules if the shared implementation cannot demonstrate a maintenance benefit.
Both paths share test cases and a portable data format. Playback, storage, networking, scheduling, keys and UI stay native.

**What it takes.** Plan for an Apple silicon Mac, Xcode, a physical iPhone and Android regression coverage.
Allow [7–14 engineering days for feasibility and 39–71 in total to a beta candidate](./build-plan.okf.md#capacity-and-dependencies).
Re-estimate after the first experiment. The proposal assumes iPhone first, iOS 17 or later, and no account or required AI service.
The main [differences from Android](./evidence-map.okf.md) are foreground file transfers, HTTPS-only model servers and deferred local inference.

| Milestone | What the listener can do | Decision before going further |
| --- | --- | --- |
| 01–04 · Feasibility | Run the same library example on Android and iPhone Simulator | Compare behavior, build cost and an independent Swift replacement. Choose KMP or native rules |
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

## Proposed decisions

- [001 · Native SwiftUI and optional Kotlin Multiplatform](./decisions/adr-001-shared-rules.okf.md)
- [002 · Native media and conservative transfers](./decisions/adr-002-background-work.okf.md)
- [003 · Portable library and local storage](./decisions/adr-003-local-library.okf.md)
- [004 · Optional AI and explicit destinations](./decisions/adr-004-optional-ai.okf.md)
- [005 · Frontier review and replaceable Qwen workers](./decisions/adr-005-build-workers.okf.md)

Return to the [repository specs](../index.md).
