---
type: solution-design
title: "Recall Pods for iOS — Solution design"
description: "A file-by-file extraction plan, native service boundaries and portability checks."
resource: "./index.md"
tags:
  - ios
  - solution-design
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../solution-design.okf.md"
    description: "Android components"
  - resource: "../decisions/adr-009-one-way-packages.okf.md"
    description: "Dependency direction"
  - resource: "../../settings.gradle.kts"
    description: "Current Gradle modules"
  - resource: "./decisions/adr-001-shared-rules.okf.md"
    description: "Framework decision"
---

# Share decisions, keep device services native

Today [settings.gradle.kts](../../settings.gradle.kts) includes only `:app`. Preserve its application ID, versioning,
SQLite v4, Compose, Media3, WorkManager and AI implementations. Add one native iPhone project in this repository.
The diagram and layout below show the optional shared library under evaluation in [ADR-001](./decisions/adr-001-shared-rules.okf.md).
**The native path is the current choice** ([ADR-006](./decisions/adr-006-swift-rules-first.okf.md)): the iPhone rules go in `ios/RecallRules`, and each client runs the same fixtures.
Keep both clients buildable from a checkout. Never require a hosted build API, remote package registry for our own code,
cloud database or model service to open the library.

## Context and direction of dependencies

```mermaid
flowchart TB
    listener["Listener"] --> android["Android · Compose"]
    listener --> apple["iPhone · SwiftUI"]
    android --> aj["Android coordinators and adapters"]
    apple --> sw["Swift coordinators and protocols"]
    sw --> bridge["RulesBridge · Swift wrapper"]
    aj --> rules["shared · deterministic Kotlin rules"]
    bridge --> rules
    aj --> ad["Media3 · WorkManager · SQLite · OkHttp"]
    sw --> ios["AVPlayer · BGTaskScheduler · SQLite · URLSession · Keychain"]
    ad --> hosts["Publishers and optional directory"]
    ios --> hosts
    ad -. consent .-> ai["Selected model backend"]
    ios -. consent .-> ai
    fixtures["contracts/v1 · synthetic cases"] -. tests .-> aj
    fixtures -. tests .-> sw
```

Platform coordinators own effects and retries. Pass plain snapshots to pure functions and receive plans.
An actor serializes library mutations on iOS. Revalidate after every suspension point, then perform the final
file and row transition without yielding to another mutation. A single actor alone does not protect across an `await`.
See [persistence recovery](./data-schema.okf.md#mutations) and [network rules](./decisions/adr-002-background-work.okf.md).

## Reuse inventory

Paths below are relative to [the Android package root](../../app/src/main/java/app/recall/pods/).
“Move” means one production source compiled for both clients after the proof. “Split” requires a new test at the boundary.
“Contract” means shared examples and expected behavior with separate device implementations.

| Android source | Treatment | What remains platform-specific or needs proof |
| --- | --- | --- |
| [policy/Retention.kt](../../app/src/main/java/app/recall/pods/policy/Retention.kt), `MemorySaverSettings.kt` | Move first, including `EpState`, `Plan` and day constants | Clock, preferences, checking live files and honoring loaded IDs. Compare SQL inbox cutoff to the same vectors |
| `model/Models.kt`, `feed/Transcripts.kt` | Move `Segment`, normalized feed values, SRT/VTT parsing and chunking as needed | Keep absolute `Episode.filePath` out of Swift contracts. Compare Unicode, CRLF, cue times and oversized segments |
| [ai/Bm25.kt](../../app/src/main/java/app/recall/pods/ai/Bm25.kt) | Move tokenization and paged scorer | Native database fetches 2,000 chunks per page in stable order. Keep one scorer per query, batch across Swift, measure copies |
| `play/PlaybackRules.kt`, `policy/PlaybackFiles.kt` | Split `positionToSave` from Android controller checks | Media ownership and synchronized protection stay native. Test real vs feed duration and pause races |
| `policy/DownloadPolicy.kt`, `DownloadGate.kt` | Split facts, decisions and data-plan confirmation | Android connectivity, `IOException`, preferences and WorkManager remain. iOS maps its own observations and cancellation |
| [ai/PromptBudget.kt](../../app/src/main/java/app/recall/pods/ai/PromptBudget.kt), `ai/Features.kt` | Split estimation, window selection, prompt construction, citations and save eligibility | Replace JVM `Character` and `codePointAt` assumptions, test surrogate boundaries. Leave database, session and stream coordination outside |
| `ui/ModelActions.kt`, `ai/LlmBackend.kt`, `ai/ServerPolicy.kt` | Split pure selection and session rules when a second consumer exists | Replace Android catalog enums with capabilities at the edge. URI, DNS, TLS, credentials, SDK callbacks and memory limits stay native |
| [feed/FeedParser.kt](../../app/src/main/java/app/recall/pods/feed/FeedParser.kt), `Net.kt` | Contract for XML normalization, limits, directory and downloads | SAX, Java date parsing and OkHttp cannot move directly. Use Foundation XML parsing with external entities disabled and a bounded transport |
| `data/Store.kt`, `Sync.kt`, `MemorySaver.kt` | Contract for identity, SQL semantics, transactional writes and recovery | Android SQLiteOpenHelper and locks remain. iOS owns SQLite, sandbox files and mutation serialization |
| `diag/AppLogs.kt`, `ai/AiReport.kt` | Contract for allowed fields, immutable preview, report schema and delivery | OS diagnostics, mail and sharing UI stay native. No generic text logging |
| `ui/`, `MainActivity.kt`, `play/PlaybackService.kt`, `work/`, vendor backends | Native | Reuse journeys, test scenarios and design intent. Implement SwiftUI navigation, playback, accessibility, tasks and adapters separately |

## Proposed layout and extraction order

```text
app/                         existing Android application and its adapter tests
shared/src/commonMain/       rules in existing app.recall.pods packages
shared/src/commonTest/       kotlin.test behavior tests
shared/src/iosMain/          thin Apple framework facade only where required
ios/RecallPods.xcodeproj/    shared RecallPods scheme
ios/RecallRules/             retention rules, no imports
ios/RecallLibrary/           feed parser and download, SQLite library, follow model
ios/RecallPods/              Views, Library, Media, Network, AI, RulesBridge
ios/RecallPodsTests/         native adapters and cross-language checks
ios/RecallPodsUITests/       fixture journeys
contracts/v1/                inputs, expected outputs and versioned schemas
```

1. Freeze outputs from Android and describe intentional differences. Compile empty targets and prove both build hosts.
2. Move one rule at a time. Preserve package names for Android call sites. A Kotlin `internal` declaration loses visibility across modules. Use a narrow public function or keep a delegating Android wrapper and migrate its tests. No duplicate algorithm.
3. Preserve the existing [dependency graph](../decisions/adr-009-one-way-packages.okf.md). Extend checks recursively over shared roots and the combined package set, including a package moved entirely out of `app`. Ban Android, JVM, Apple and vendor imports in common code. Only `RulesBridge` imports the generated framework in Swift.
4. Keep common tests free of JUnit, Android contexts and filesystem assumptions. Run existing JVM tests against the real consuming app. Compare independent fixture outputs through the Swift wrapper. Reject unexplained drift before removing the old path.

## Quality gates

Measure cold and incremental builds, release size, peak memory and 50,000-chunk search on named hardware before and after extraction.
Require zero parity mismatches, zero private markers in diagnostics and zero protected-file deletions.
Report which rule families now have one implementation, which share only fixtures, and which remain native.
Do not set a line-count quota. Performance and replacement checks are in the [test spec](./test-spec.okf.md#budgets).
