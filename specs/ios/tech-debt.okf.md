---
type: tech-debt
title: "Recall Pods for iOS — Risks and exits"
description: "What could make the iPhone plan expensive and how to change course."
resource: "./index.md"
tags:
  - ios
  - tech-debt
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "./solution-design.okf.md"
    description: "System boundaries"
  - resource: "../tech-debt.okf.md"
    description: "Android risks"
  - resource: "./build-plan.okf.md"
    description: "Decision points"
---

# Risks and exit conditions

This register describes proposed controls. Reassess at each [gate](./build-plan.okf.md#decisions-and-handoff).
The frontier reviewer owns technical evidence. The product owner resolves changes to scope and distribution.

| Risk | First warning | Prevention and exit | Review |
| --- | --- | --- | --- |
| IOS-TD-01 · Build coupling | Android needs Xcode, Gradle resolution conflicts or release grows | Test clean Linux and Mac builds. Isolate toolchain changes. Revert extraction and use native Swift with identical vectors if the measured benefit is poor | 03–04 |
| IOS-TD-02 · Framework leaks | Generated types appear in views or storage, repeated bridging copies | Restrict imports to the wrapper. Batch ranked pages. Compile the independent Swift path without the framework. Reimplement only the expensive boundary | 04, 08 |
| IOS-TD-03 · Platform divergence | SQL inbox differs from retention, text boundaries or ties differ | Fix and version the expected behavior before the adapter. Compare both clients with one external corpus on every rule change | 04 onward |
| IOS-TD-04 · Lost media or metadata | Late completion, preview mismatch, locked file or interrupted migration | One writer, identity and revision checks, restart journal and failure injection. Suspend cleanup on uncertainty and preserve recoverable data | 05–07 |
| IOS-TD-05 · Costly or stale downloads | Unclassifiable VPN, no scheduled wake, metered fallback | Fail closed, show waiting, allow manual refresh, never require unattended transfer. Defer unattended downloads until proven on devices | 06 |
| IOS-TD-06 · Service dependence | Directory unavailable, local TLS setup fails, provider stops working | Direct RSS, independent offline search, clear permission and setup states, replaceable providers. Never route to another provider by default | 08–09 |
| IOS-TD-07 · Device and licensing limits | Unsupported engine, startup failure, heat or unclear file rights | Leave optional backend out. Validate one provider at a time and permit independent removal of every SDK and catalog entry | 12 |
| IOS-TD-08 · Worker drift | Unrelated edits, missing symbol, test altered, model unavailable | Reject the whole patch. Preserve tests and use the written contract, independent compiler and alternate reviewer. CI runs without any model | 02 onward |
| IOS-TD-09 · Mac or store dependency | CI quota, incompatible SDK, missing signing access | Reproduce locally on a compatible Mac. Preserve unsigned test builds separately from owner signing. Keep release pending until distribution checks pass | 01, 03, 11 |
| IOS-TD-10 · Export exposure | Secret, private feed token or unreviewed history in a snapshot | Test exclusions, warn before saving, support cancellation, delete staging files. Stop export on uncertain credential handling | 10 |
| IOS-TD-11 · Ignored taps, unexplained | Three taps ignored or undone in Simulator on 2026-12-28: "Stop playback", the "Add" tab, the search box | See [below](#ignored-taps). Try the same steps on a real iPhone. Close only when explained | 09, 11 |

## <a id="ignored-taps"></a>IOS-TD-11: ignored taps

**Open. The cause is not known, and it may be a bug in the app.** The first was on `main` (run 52292724959), the others on the report branch (run 52318455607, attempts 3 and 4).

- Counting taps on hosted Macs found 0 ignored of 414 in the app and 0 of 468 on a bare screen without the app's code, so it says nothing about whose fault it is.
- The failing runs were not slower than the passing ones, and the Mac image was the same.
- Until it is explained, a UI test may repeat a tap **once**, after 5 seconds without its expected effect and only if the control is still there. Each repeat is recorded and shown as a warning. A second ignored tap in a row, or more than one repeat in a run, fails the check.

## What remains platform-bound

An iPhone client still depends on Apple's build tools, device APIs, signing and selected distribution channel.
SwiftUI and AVFoundation remain iOS investments. KMP still brings a Kotlin toolchain while selected.
The portability goal is to confine those dependencies and prove exits for **business rules, user data, AI providers, directory, CI and developer models**.

Before adding a dependency record its job, license, update policy, data it receives, transitive SDKs, supported platforms,
replacement, migration cost and a test that works with it absent. Prefer a standard library or existing adapter when it covers the requirement.
Review lockfiles and provenance. Do not require telemetry, remote flags or an account to exercise a local feature.
