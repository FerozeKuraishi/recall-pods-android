---
type: decision
title: "POD-ADR-002: A Saved Sentinel Detects Native Crashes While a Model Starts"
description: "MADR (Markdown Any Decision Record) capturing a Business, Architecture, or Technical decision alongside machine-enforceable constraints for coding agents."
resource: "src/pod/"
tags:
  - decision
  - madr
  - adr
  - phase-2
aidlc:
  module_code: "POD"
  decision_id: "POD-ADR-002"
  domain: "architecture"
  status: "accepted"
  date: "2026-12-24"
generated:
  by: "agent/qwen4-35b-a3b"
  at: "2026-12-24T18:00:00Z"
sources:
  - resource: "../01-product/product-spec.okf.md"
    description: "Upstream product requirements and business invariants"
  - resource: "./solution-design.okf.md"
    description: "Module solution architecture"
---

# <a id="adr-002"></a>`POD-ADR-002`: A Saved Sentinel Detects Native Crashes While a Model Starts

* **Decision Domain:** `architecture`
* **Status:** `accepted`
* **Date:** `2026-12-24`
* **Deciders:** `Claude Opus 5.5 (architecture), qwen4:35b-a3b (implementation)`
* **Impacted Code Path (`resource`):** `src/pod/`
* **Supersedes / Superseded By:** `None`

> **Path Convention Note:** When instantiated inside a nested `src/pod/decisions/` directory, reference module-level specs using `../product-spec.okf.md`, `../solution-design.okf.md`, and `../tech-debt.okf.md`.

---

## 1. Context and Problem Statement

Native SIGSEGV and driver crashes can occur when a model starts on diverse Android OEMs and emulators. These crashes kill the process before any exception handler runs, leaving no in-memory trace. The app must detect that a crash happened during model initialization, demote the offending accelerator, and fall back to a safe path on the next launch. This intersects [`POD-REQ-06`](../01-product/product-spec.okf.md#req-06) (let the listener choose where AI runs) and [`POD-REQ-07`](../01-product/product-spec.okf.md#req-07) (download models that resume and are checked before use).

---

## 2. Decision Drivers

* **Driver 1 — Business / Value:** Must support [`POD-REQ-06`](../01-product/product-spec.okf.md#req-06) so the listener can choose an accelerator without risking a crash loop that makes the app unusable.
* **Driver 2 — Quality Attribute / NFR:** Must survive process death mid-init across OEMs and emulators; a crash during native model start cannot be caught by try/catch alone.
* **Driver 3 — Operational / Delivery Constraint:** Must work on devices where GPU delegates SIGSEGV in native code (notably x86_64 emulators) without user intervention.
* **Driver 4 — Agent Maintainability:** The sentinel pattern must be explicit, deterministic, and testable in isolation via the `CrashGuardStore` interface without an Android runtime.

---

## 3. Considered Options

1. **Option 1:** Synchronous SharedPreferences sentinel written before model init; recovered on next process start.
2. **Option 2:** In-memory flag checked by a `Thread.setDefaultUncaughtExceptionHandler` or signal handler.
3. **Option 3:** No guard; rely on the OS to restart and let the user manually switch accelerators.

---

## 4. Decision Outcome

**Chosen Option:** **Option 1 — Synchronous SharedPreferences sentinel**, because it survives process death (the only reliable way to detect a native SIGSEGV that kills the process), requires no signal-handler complexity, and is testable in JVM unit tests through the `CrashGuardStore` interface.

### 4.1 Consequences

* **Good (Positive Consequences):**
  * `+` The app demotes a crashing accelerator automatically on the next launch without user action.
  * `+` The `CrashGuardStore` interface allows pure JVM unit tests (`CrashGuardTest`, `ModelOpenTest`) with no Android runtime.
  * `+` The `OncePerProcess` helper ensures the guard is created exactly once per process lifetime.
* **Bad (Negative Consequences / Trade-offs):**
  * `-` Synchronous `commit()` on the write path adds a small I/O cost during model start.
  * `-` The sentinel must be scoped to a version string; a stale sentinel from a prior app version is cleared on scope mismatch, which means crash history resets on upgrade.
* **Resulting Technical Debt (if any):**
  * `~` Not recorded.

### <a id="const-adr-002-01"></a>4.2 Confirmation & Agent Guardrails

> **Mandatory Rules for Coding & Review Agents (`POD-CONST-ADR-002-01`):**
> - **MUST:** Use `CrashGuard.beginInit(key)` before any native model initialization and call `markSuccess(key)` or `markFailed(key)` after it completes or fails without crashing.
> - **MUST NOT:** Bypass `CrashGuard.candidateOrder()` to select an accelerator; always derive the candidate list through the guard so failed accelerators are excluded.
> - **Automated Verification:** Verified by `CrashGuardTest` and `ModelOpenTest`.

---

## 5. Pros and Cons of the Options (MADR Deep Dive)

### 5.1 Option 1: Synchronous SharedPreferences sentinel
* **Description:** Before starting a model, `CrashGuard.beginInit(key)` synchronously commits a sentinel key to SharedPreferences. If the process crashes during native init, the sentinel remains on disk. On the next launch, `recoverFromPriorCrash()` reads the sentinel, confirms the last exit was a crash, and adds the key to the failed set. `candidateOrder()` then excludes that accelerator.
* **Pros:**
  * `+` Survives process death, which is the only reliable detection method for native SIGSEGV.
  * `+` Satisfies Driver 1 and Driver 2 directly.
  * `+` Testable in JVM unit tests via the `CrashGuardStore` interface.
* **Cons:**
  * `-` Synchronous `commit()` adds I/O overhead during model start.

### 5.2 Option 2: In-memory flag with uncaught exception handler
* **Description:** Register a `Thread.setDefaultUncaughtExceptionHandler` or a signal handler that sets an in-memory flag before the crash, then check it on restart.
* **Pros:**
  * `+` No disk I/O on the happy path.
* **Cons:**
  * `-` Does not survive process death; a native SIGSEGV kills the process before any handler can write to disk.
  * `-` Violates Driver 2 (must survive process death).

### 5.3 Option 3: No guard; rely on OS restart
* **Description:** Let the OS restart the app after a crash and ask the user to manually switch accelerators.
* **Pros:**
  * `+` Zero upfront implementation effort.
* **Cons:**
  * `-` Fails to solve the problem described in [`POD-REQ-06`](../01-product/product-spec.okf.md#req-06); the user faces a crash loop with no automatic recovery.
  * `-` Poor experience on emulators where GPU delegates reliably SIGSEGV.
