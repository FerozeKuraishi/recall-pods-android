---
type: decision
title: "Recall Pods for iOS — IOS-ADR-001 · Native SwiftUI and optional Kotlin Multiplatform"
description: "Choose the iPhone stack, compare six reuse strategies and define when a shared Kotlin library earns its cost."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
  decision_id: "IOS-ADR-001"
  date: "2026-12-26"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:25:00Z"
sources:
  - resource: "../product-spec.okf.md"
    description: "Listener expectations and iPhone scope"
  - resource: "../solution-design.okf.md"
    description: "Android files and portability constraints"
  - resource: "../../decisions/adr-009-one-way-packages.okf.md"
    description: "Android boundaries"
  - resource: "../../../build.gradle.kts"
    description: "Plugin versions"
  - resource: "../../../gradle/wrapper/gradle-wrapper.properties"
    description: "Wrapper version"
---

# <a id="adr-001"></a>IOS-ADR-001 · Native SwiftUI and optional Kotlin Multiplatform

**Status** — proposed on 26 December 2026. [Gate 01](../build-plan.okf.md#gate-01) remains open. No iPhone build or benchmark has run.
[IOS-ADR-006](./adr-006-swift-rules-first.okf.md) changes the order: Swift rules ship first and the KMP experiment below is deferred to [IOS-WU-13](../build-plan.okf.md#wu-13).

## Decision

**iOS does not require Kotlin Multiplatform (KMP).** Build Recall Pods for iPhone with
[Swift, SwiftUI and Xcode](https://developer.apple.com/ios/get-started/). Keep the Android app in Kotlin and Jetpack Compose.
Share the behavior specification, synthetic test cases and [portable library format](../data-schema.okf.md#export) in every configuration.

Test [KMP for business logic](https://kotlinlang.org/docs/multiplatform/multiplatform-share-on-platforms.html) on **episode retention** first.
Expose the rule to the iPhone app through a Swift protocol. Adopt the shared implementation only if it passes the [decision criteria](#selection)
and reduces maintenance. If the evidence is inconclusive, ship Swift rules on iOS and keep the existing Kotlin rules on Android.

## Why this fits Recall Pods

- **One rule can protect both libraries.** [Retention.plan](../../../app/src/main/java/app/recall/pods/policy/Retention.kt)
  sorts by publication time and ID, takes the newest N, then filters played and blocked episodes. Reversing those steps
  changes which episodes download. A shared function can fix that once. A common fixture catches the mistake in either implementation.
- **Most device work stays native.** The player, OS scheduling, network permissions, Keychain, SQLite access and file deletion
  depend on device state. The rule returns candidate IDs. The [library writer](../data-schema.okf.md#mutations) still rechecks
  the loaded item and current file immediately before deletion. KMP cannot remove the need for those iPhone checks.
- **Existing Kotlin has different portability costs.** [BM25](../../../app/src/main/java/app/recall/pods/ai/Bm25.kt) is a promising second candidate.
  [PromptBudget](../../../app/src/main/java/app/recall/pods/ai/PromptBudget.kt) uses JVM character helpers and
  [FeedParser](../../../app/src/main/java/app/recall/pods/feed/FeedParser.kt) uses SAX and Java date parsing.
  Evaluate each against the [source inventory](../solution-design.okf.md#reuse-inventory) before moving it.

## Options compared

Prioritize safe offline operation, preserving Android behavior and the ability to change implementations.
Then compare recurring maintenance savings with build, integration and replacement costs.

| Approach | Reuse from this repository | New work and ongoing cost | Exit cost and decision |
| --- | --- | --- | --- |
| SwiftUI + Swift rules | Requirements, fixtures, SQL semantics and export format | Translate relevant Kotlin rules, review two implementations and run the same cases on both | Independent builds. Keep as the baseline and fallback |
| SwiftUI + KMP rules | Selected Kotlin sources and common tests, including retention | Kotlin/Native framework, Swift conversions, Gradle and Xcode compatibility checks | Replace one adapter and port the shared rules. Preferred experiment |
| [Compose Multiplatform](https://kotlinlang.org/docs/multiplatform/compose-multiplatform-and-jetpack-compose.html) + KMP | Some composables and Kotlin logic after separating Android dependencies | Adapt navigation, lifecycle and player integration. Verify accessibility and platform behavior on iPhone | Replacing the framework also affects screens. Defer unless UI duplication becomes a measured cost |
| [Flutter](https://docs.flutter.dev/platform-integration/platform-channels) | Fixtures and product behavior. Selected native code through platform channels | Build screens in Dart and maintain plugins or platform channels. Sharing UI requires changing Android too | A later exit rewrites Flutter screens. No existing Dart investment to preserve |
| [React Native](https://reactnative.dev/docs/native-platform) | Fixtures and selected platform functions via native modules | Add JavaScript or TypeScript, a runtime and native module integration for device services | A later exit replaces React screens and modules. Little direct reuse of Compose |
| Rust or C++ core with native UIs | Rule definitions and fixtures | Rewrite the algorithms, maintain bindings and debug native builds on both platforms | Both clients depend on a new native interface. Revisit only for a demonstrated performance bottleneck |

KMP and Compose Multiplatform address separate choices. A SwiftUI app can call a
[compiled Kotlin framework](https://kotlinlang.org/docs/multiplatform/multiplatform-ios-integration-overview.html)
without sharing a single screen. With the proposed direct integration, the build host needs Gradle and a JDK as well as Xcode.
The iPhone user installs one app. Neither a separate JVM installation nor Qwen 4 is required on the phone.
The [frontier model and Qwen 4](../aidlc-workflow.okf.md) can work on either implementation.

## Toolchain experiment

- [Root plugins](../../../build.gradle.kts) declare AGP 9.4.1 and Compose compiler plugin 2.4.20. The [wrapper](../../../gradle/wrapper/gradle-wrapper.properties) uses Gradle 9.8.0. The Compose declaration alone does not establish the resolved Kotlin compiler version.
- The [KMP compatibility matrix](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html) lists KMP 2.4.20 through Gradle 9.7.0 and AGP 9.3.1. Its 2.5.0 row covers the repository's Gradle and AGP versions and lists Xcode 27.0. Treat that as a candidate. Recheck the table, installed SDKs, deployment target, built-in Kotlin and Compose alignment before pinning. Keep any required toolchain change separate and reversible. Never downgrade Android silently.
- Use a library with `jvm()` for plain JVM tests, `iosArm64()` and `iosSimulatorArm64()`. First prove `:app` can consume the pure JVM variant, including R8. Keep it Android-free. If Android-specific variants are necessary, evaluate the [Android KMP library plugin](https://developer.android.com/kotlin/multiplatform/plugin) in a separate experiment. Avoid two indistinguishable variants.
- On an [Apple silicon Mac](https://kotlinlang.org/docs/native-target-support.html), declare a local `RecallRules` framework. Try [direct Xcode integration](https://kotlinlang.org/docs/multiplatform/multiplatform-direct-integration.html) via `:shared:embedAndSignAppleFrameworkForXcode` inside the Xcode build phase. Document the script's paths, environment and sandbox implications. A locally built XCFramework is an alternative. No required private registry, CocoaPods server or hosted CI.
- Keep [Swift/Objective-C interoperability](https://kotlinlang.org/docs/native-objc-interop.html) inside a wrapper. Inspect generated headers and test nullability, boxed numbers, threading and copy cost. Build the JVM and Apple branches on their actual hosts.

## <a id="selection"></a>Decision criteria for production

1. Build the SwiftUI shell and a Swift implementation of the retention protocol first. Run the
   [same cases](../test-spec.okf.md#fixtures) on Android and Swift, including the tied publication dates,
   loaded item, blocked download, nullable times and 64-bit IDs in [IOS-04B](../../briefs/IOS-04B/brief-test.md).
2. Run the KMP implementation through both apps. Require identical ordered results, no protected deletions,
   clean Android builds without Xcode and successful Apple device and simulator builds. A skipped KMP target cannot justify adoption.
3. Compare the [build and size measurements](../test-spec.okf.md#budgets) on the same hosts. Resolve regressions
   above the proposed 15% build-time or 5% Android size thresholds. Record iOS build time, size and conversion cost separately.
4. On disposable branches, apply the same sample change to both designs, such as a new grace-period exception.
   Record production files touched, adapter edits, review time and test time. Separate setup effort from the cost of the next change.
   Prefer KMP only when the change stays in one rule implementation and the expected repeat savings justify maintaining the bridge.
5. Run the exit test below. Record the comparison, decision and unresolved checks in the [evidence map](../evidence-map.okf.md#record).
   If native Swift also fails parity, correct it before enabling cleanup. Neither design may waive the safety checks.

## Exit test

Run the same retention cases through a small independent Swift implementation in a test target with the framework unlinked.
Then build a throwaway app configuration using that implementation with the Xcode Gradle phase removed.
No view, store, fixture or serialized data may change. Discard the duplicate production path after deciding.
If the experiment fails, keep Android Kotlin in place, retain the tested Swift implementation and replace shared
compilation checks with dual native contract runs. Apple build tools, signing and device APIs remain platform dependencies.

Revisit this decision if duplicated fixes repeatedly diverge, a toolchain upgrade blocks either release, or the framework
starts appearing outside `RulesBridge`. Adding a second shared rule requires its own parity and cost check.
