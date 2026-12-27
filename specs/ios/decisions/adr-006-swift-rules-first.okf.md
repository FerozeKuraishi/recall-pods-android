---
type: decision
title: "Recall Pods for iOS — IOS-ADR-006 · Swift rules first, Kotlin sharing later"
description: "Write the iPhone rules in Swift against shared test cases, and defer the Kotlin Multiplatform experiment until it has a reason."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "accepted"
  decision_id: "IOS-ADR-006"
  date: "2026-12-26"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-26T16:00:00Z"
sources:
  - resource: "./adr-001-shared-rules.okf.md"
    description: "Options compared and adoption criteria"
  - resource: "../../../build.gradle.kts"
    description: "AGP and Kotlin versions"
  - resource: "../../../gradle/wrapper/gradle-wrapper.properties"
    description: "Gradle version"
---

# IOS-ADR-006 · Swift rules first, Kotlin sharing later

**Accepted** on 26 December 2026, when the owner asked for the plan to be reviewed, changed and started.
It changes the order of work in [IOS-ADR-001](./adr-001-shared-rules.okf.md). The comparison and criteria there still apply.

## Decision

1. Write the iPhone rules in Swift. Android keeps its Kotlin rules, unchanged.
2. Both apps run the same cases from `contracts/v1/`. People write the expected results from the requirements. Nobody generates them from either implementation.
3. Don't move Android code or add Kotlin Multiplatform (KMP) now. The experiment becomes [IOS-WU-13](../build-plan.okf.md#wu-13), which is optional.

## Why

- **KMP needs an Android toolchain change first.** The [compatibility guide](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html),
  read on 26 December 2026, lists Kotlin 2.4.20 up to Gradle 9.7.0 and AGP 9.3.1. This repository uses Gradle 9.8.0 and AGP 9.4.1.
  Kotlin 2.5.0 covers both. Upgrading the compiler while a release waits for its final checks adds risk to Android for no listener benefit.
- **The first rule is small.** `Retention.plan` is about 25 lines of logic. Shared cases catch a difference between two copies at far less cost than a framework, a bridge and a Gradle step in every Xcode build.
- **IOS-ADR-001 already required the Swift version** as its baseline and exit test. Building it first wastes nothing.

## Cost

Two implementations can drift. A rule change now means editing two files and one set of cases. The shared cases only catch what they cover,
so every rule change adds a case.

## When to run the KMP experiment

Start IOS-WU-13 when Android is on a supported Kotlin version for its own reasons, **and** either of these is true:

- the same rule fix had to be made twice on two separate occasions, or the two apps disagreed in a released build;
- a larger rule, such as [BM25 ranking](../../../app/src/main/java/app/recall/pods/ai/Bm25.kt), can't be kept equal with shared cases.
