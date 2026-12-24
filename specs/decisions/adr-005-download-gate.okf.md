---
type: decision
title: "POD-ADR-005: One Network Decision, Rechecked During Each Transfer"
description: "MADR (Markdown Any Decision Record) capturing a Business, Architecture, or Technical decision alongside machine-enforceable constraints for coding agents."
resource: "src/pod/"
tags:
  - decision
  - madr
  - adr
  - phase-2
aidlc:
  module_code: "POD"
  decision_id: "POD-ADR-005"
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

# <a id="adr-005"></a>`POD-ADR-005`: One Network Decision, Rechecked During Each Transfer

* **Decision Domain:** `architecture`
* **Status:** `accepted`
* **Date:** `2026-12-24`
* **Deciders:** `Owner / Claude Opus 5.5 (reviewer)`
* **Impacted Code Path (`resource`):** `src/pod/policy/`
* **Supersedes / Superseded By:** `None`

> **Path Convention Note:** When instantiated inside a nested `src/<module>/decisions/` directory, reference module-level specs using `../product-spec.okf.md`, `../solution-design.okf.md`, and `../tech-debt.okf.md`.

---

## 1. Context and Problem Statement

The app must honor the user's download network setting (Wi-Fi only vs. any network) for the entire duration of every transfer, not just at the moment a download is initiated. Network conditions can change mid-transfer: the user may leave Wi-Fi range, a captive portal may appear, or the connection may drop. A single check at the start would allow a transfer to continue on an unwanted network type after conditions change. This decision governs how [`POD-REQ-08`](../01-product/product-spec.okf.md#req-08) is enforced at runtime.

---

## 2. Decision Drivers

* **Driver 1 — Business / Value:** Must satisfy [`POD-REQ-08`](../01-product/product-spec.okf.md#req-08): "Honor the download network setting for the whole transfer."
* **Driver 2 — Quality Attribute / NFR:** Network conditions are volatile on mobile; a one-time check cannot guarantee compliance for the full transfer.
* **Driver 3 — Operational / Delivery Constraint:** The app must not silently consume mobile data when the user has chosen Wi-Fi only, nor stall indefinitely when no network is available.
* **Driver 4 — Agent Maintainability:** The decision logic must be deterministic, testable in isolation, and free of hidden state so that coding agents can verify correctness without running the full app.

---

## 3. Considered Options

1. **Option 1:** Centralize the decision in `DownloadPolicy.decide()` (pure function over `NetworkFacts`), and re-evaluate it at a fixed interval during each transfer via `DownloadGate`.
2. **Option 2:** Check network type once at the start of each transfer and trust that result for the duration.
3. **Option 3:** Delegate network gating entirely to Android's `WorkManager` `NetworkType` constraint, with no in-transfer recheck.

---

## 4. Decision Outcome

**Chosen Option:** **Option 1 — Centralize the decision in `DownloadPolicy.decide()` and recheck via `DownloadGate`**, because it satisfies [`POD-REQ-08`](../01-product/product-spec.okf.md#req-08) for the whole transfer, keeps the decision logic pure and testable, and gives the app immediate feedback when conditions change.

### 4.1 Consequences

* **Good (Positive Consequences):**
  * `+` The network decision is a single, deterministic function (`DownloadPolicy.decide`) that can be unit-tested without Android framework dependencies.
  * `+` `DownloadGate` enforces the decision continuously during a transfer, so a mid-transfer network change immediately blocks or unblocks the transfer.
  * `+` The `WifiOnlyBlocked` exception carries a `NetworkDecision` reason, giving callers structured information for user-facing messages.
* **Bad (Negative Consequences / Trade-offs):**
  * `-` `DownloadGate` is not thread-safe; it must be instantiated once per transfer and used from a single coroutine or thread.
  * `-` The 1-second recheck interval adds a small but measurable overhead during long transfers.
* **Resulting Technical Debt (if any):**
  * `~` Not recorded.

### <a id="const-adr-005-01"></a>4.2 Confirmation & Agent Guardrails

> **Mandatory Rules for Coding & Review Agents (`POD-CONST-ADR-005-01`):**
> - **MUST:** Use `DownloadPolicy.decide(facts, wifiOnly)` as the single source of truth for whether a download may proceed. All network-type logic lives in this function.
> - **MUST:** Use `DownloadGate` to re-evaluate the decision during any long-running transfer. Call `gate.check()` before each chunk or segment write.
> - **MUST NOT:** Cache or trust a network decision beyond the current transfer. Do not store a `NetworkDecision` result for use in a later transfer or session.
> - **MUST NOT:** Duplicate network-type logic (e.g., checking `ConnectivityManager` directly) outside `DownloadPolicy`.
> - **Automated Verification:** Verified by `DownloadGateTest` and `DownloadAndLogsTest`.

---

## 5. Pros and Cons of the Options (MADR Deep Dive)

### 5.1 Option 1: Centralize in `DownloadPolicy.decide()`, recheck via `DownloadGate`
* **Description:** A pure function evaluates `NetworkFacts` against the user's Wi-Fi-only preference and returns a `NetworkDecision`. `DownloadGate` calls this function at a fixed interval during each transfer and throws `WifiOnlyBlocked` if the decision is not `ALLOWED`.
* **Pros:**
  * `+` Satisfies [`POD-REQ-08`](../01-product/product-spec.okf.md#req-08) for the whole transfer, not just at initiation.
  * `+` The decision function is pure and deterministic; it can be tested with synthetic `NetworkFacts` without mocking Android APIs.
  * `+` The `WifiOnlyBlocked` exception carries structured reason data for user-facing messages.
* **Cons:**
  * `-` `DownloadGate` is not thread-safe and must be used from a single thread per transfer.
  * `-` Adds a periodic check overhead during transfers.

### 5.2 Option 2: Check once at the start of each transfer
* **Description:** Evaluate the network decision once when a download begins and trust that result for the duration of the transfer.
* **Pros:**
  * `+` Zero overhead during the transfer.
  * `+` Simpler implementation.
* **Cons:**
  * `-` Violates [`POD-REQ-08`](../01-product/product-spec.okf.md#req-08): the setting is not honored for the whole transfer.
  * `-` A mid-transfer network change (e.g., user leaves Wi-Fi) would go undetected until the next transfer.

### 5.3 Option 3: Delegate entirely to `WorkManager` `NetworkType` constraint
* **Description:** Rely on Android's `WorkManager` to enforce network constraints, with no in-transfer recheck.
* **Pros:**
  * `+` Zero custom code for network gating.
  * `+` Leverages platform scheduling and constraints.
* **Cons:**
  * `-` `WorkManager` constraints are evaluated at job start, not during the transfer. A transfer that begins on Wi-Fi can continue on cellular if the network changes mid-transfer.
  * `-` Does not satisfy [`POD-REQ-08`](../01-product/product-spec.okf.md#req-08) for the whole transfer.
  * `-` Provides no structured reason for the block, making user-facing messages harder to produce.
