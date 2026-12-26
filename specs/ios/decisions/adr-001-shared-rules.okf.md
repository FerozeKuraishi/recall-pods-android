---
type: decision
title: "Recall Pods for iOS — IOS-ADR-001 · A replaceable rules library"
description: "Trial KMP behind a Swift interface and require a measured exit."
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
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../../decisions/adr-009-one-way-packages.okf.md"
    description: "Android boundaries"
  - resource: "../../../build.gradle.kts"
    description: "Plugin versions"
  - resource: "../../../gradle/wrapper/gradle-wrapper.properties"
    description: "Wrapper version"
---

# IOS-ADR-001 · A replaceable rules library

**Proposed.** Reconsider after [the retention experiment](../build-plan.okf.md#wu-04).
The existing logic and tests are in Kotlin. A shared rule is valuable when changes to it otherwise have to land twice.

| Option | Reuse now | Cost of ownership and exit |
| --- | --- | --- |
| KMP library + SwiftUI · recommended trial | Kotlin policies, scoring, parsers, prompt planning and common tests | Two toolchains and a language boundary. Isolate the framework behind Swift protocols |
| SwiftUI + native Swift rules | Specifications, contracts, data formats and golden cases | Independent builds, duplicate fixes. Use if portability or build gates fail |
| Share UI with Compose Multiplatform | Potential reuse after separating Android UI dependencies | Still requires native playback, tasks and accessibility checks. Ties both screens and rules to a framework |
| Rewrite in Flutter, React Native or a new Rust/C++ core | Product decisions and test data | Requires new bindings or runtime and rewrites working Kotlin. Revisit only for demonstrated benefits |

## Toolchain experiment

- [Root plugins](../../../build.gradle.kts) declare AGP 9.4.1 and Compose compiler plugin 2.4.20. The [wrapper](../../../gradle/wrapper/gradle-wrapper.properties) uses Gradle 9.8.0. The Compose declaration alone does not establish the resolved Kotlin compiler version.
- The [KMP compatibility matrix](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html) lists KMP 2.4.20 through Gradle 9.7.0 and AGP 9.3.1. Its 2.5.0 row covers the repository's Gradle and AGP versions and lists Xcode 27.0. Treat that as a candidate. Recheck the table, installed SDKs, deployment target, built-in Kotlin and Compose alignment before pinning. Keep any required toolchain change separate and reversible. Never downgrade Android silently.
- Use a library with `jvm()` for plain JVM tests, `iosArm64()` and `iosSimulatorArm64()`. First prove `:app` can consume the pure JVM variant, including R8. Keep it Android-free. If Android-specific variants are necessary, evaluate the [Android KMP library plugin](https://developer.android.com/kotlin/multiplatform/plugin) in a separate experiment. Avoid two indistinguishable variants.
- On an [Apple silicon Mac](https://kotlinlang.org/docs/native-target-support.html), declare a local `RecallRules` framework. Try [direct Xcode integration](https://kotlinlang.org/docs/multiplatform/multiplatform-direct-integration.html) via `:shared:embedAndSignAppleFrameworkForXcode` inside the Xcode build phase. Document the script's paths, environment and sandbox implications. A locally built XCFramework is an alternative. No required private registry, CocoaPods server or hosted CI.
- Keep [Swift/Objective-C interoperability](https://kotlinlang.org/docs/native-objc-interop.html) inside a wrapper. Inspect generated headers and test nullability, boxed numbers, threading and copy cost. Build the JVM and Apple branches on their actual hosts.

## Exit test

Run the same retention cases through a small independent Swift implementation in a test target with the framework unlinked.
Then build a throwaway app configuration using that implementation with the Xcode Gradle phase removed.
No view, store, fixture or serialized data may change. Discard the duplicate production path after deciding.
If the experiment fails, keep Android Kotlin in place, port only needed rules into Swift, keep cross-client vectors
and replace shared compilation checks with dual native contract runs. Record fidelity, effort and cost in [Gate 01](../build-plan.okf.md#gate-01).
