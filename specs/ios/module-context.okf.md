---
type: module-context
title: "Recall Pods for iOS — Module context"
description: "Read first for the iPhone proposal, boundaries, commands and handoff."
resource: "./index.md"
tags:
  - ios
  - module-context
aidlc:
  module_code: "IOS"
  phase: "build"
  status: "proposed"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../module-context.okf.md"
    description: "Android rules"
  - resource: "../../AGENTS.md"
    description: "Repository workflow"
  - resource: "./build-plan.okf.md"
    description: "Proposed work"
---

# iOS module context

**Read in order** — [Android context](../module-context.okf.md), [repository rules](../../AGENTS.md),
[this plan](./build-plan.okf.md), the matching [acceptance criteria](./product-spec.okf.md) and decision.
`POD-` identifies Android. `IOS-` identifies proposed iOS work. `POD-WU-17` covers writing these documents only.

| Work | Existing reference | Proposed owner |
| --- | --- | --- |
| Common decisions | [policy](../../app/src/main/java/app/recall/pods/policy/), [playback rules](../../app/src/main/java/app/recall/pods/play/PlaybackRules.kt) | `shared/src/commonMain` plus matching `commonTest` |
| Transcript search and prompts | [feed](../../app/src/main/java/app/recall/pods/feed/), [ai](../../app/src/main/java/app/recall/pods/ai/) | Pure algorithms in `shared`, IO in each app |
| iPhone views and services | [Android journeys](../history/UX_PLAN.md) | `ios/RecallPods`, `ios/RecallPodsTests` and `ios/RecallPodsUITests` |
| Shared examples | [Synthetic RSS server](../../scripts/ux-fixture.cjs) | `contracts/v1` in the repository root |
| Work assignment | [Runner](../../scripts/qwen/run_ticket.py) | Frontier model writes `specs/briefs/IOS-<ticket>/`, reviews Qwen 4 output and owns integration |

Only the reference column exists at the planning baseline. Never point a build at a path in this table before its setup ticket.

**Changed on 26 December 2026.** iPhone rules live in `ios/RecallRules`, a Swift package with no Apple imports ([ADR-006](./decisions/adr-006-swift-rules-first.okf.md), [ADR-007](./decisions/adr-007-build-without-a-mac.okf.md)).
Feeds, the saved library and follow logic live in `ios/RecallLibrary`, which has no SwiftUI ([ADR-008](./decisions/adr-008-library-package.okf.md)).
The `shared/` rows above apply only if [IOS-WU-13](./build-plan.okf.md#wu-13) goes ahead.

## Rules for both apps

1. A plan selects candidate IDs. A single writer rechecks identity, policy, protections and file generation at the instant of mutation. Paused audio stays protected.
2. IDs never repeat. All disk IO, scoring and inference run off the UI thread. No filesystem paths or API keys cross the shared boundary.
3. Every offline transfer checks the gate. Unknown means wait. Stop restricted transfers before suspension. Foreground refresh must work when the OS never wakes the app.
4. One AI session per job. Invalidate on settings changes. Never silently switch to remote inference. Zero matches means zero model calls.
5. Only fixed event codes and safe structured fields in diagnostics. Never log titles, links, queries, prompts, server addresses, keys, raw outputs or exception messages. No automatic sharing.
6. Keep [ArchitectureTest](../../app/src/test/java/app/recall/pods/ArchitectureTest.kt) effective. Test new source roots separately. Preserve Android offline behavior and upgrade paths.
7. Use a branch and commit the plan, failing test and fix separately. Scope staging to the assigned files. Only the owner approves merges and distribution.

## Checks available today

```sh
node scripts/validate_okf.mjs --root specs
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --console=plain
git diff --check
```

Windows can run the Android checks with `gradlew.bat`, JDK 17 and Android SDK 37. See [future Mac checks](./live-ops.okf.md#build).
Use synthetic content only. Never send test searches to Apple, send real reports or fetch weights without approval.
Record commands, results and omissions in the [evidence map](./evidence-map.okf.md).
