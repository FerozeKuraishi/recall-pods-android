---
type: decision
title: "POD-ADR-008: Logs Hold Event Codes, Never Free Text"
description: "MADR (Markdown Any Decision Record) capturing a Business, Architecture, or Technical decision alongside machine-enforceable constraints for coding agents."
resource: "src/pod/"
tags:
  - decision
  - madr
  - adr
  - phase-2
aidlc:
  module_code: "POD"
  decision_id: "POD-ADR-008"
  domain: "technical"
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

# <a id="adr-008"></a>`POD-ADR-008`: Logs Hold Event Codes, Never Free Text

* **Decision Domain:** `technical`
* **Status:** `accepted`
* **Date:** `2026-12-24`
* **Deciders:** `Project owner`
* **Impacted Code Path (`resource`):** `src/pod/`
* **Supersedes / Superseded By:** `None`

> **Path Convention Note:** When instantiated inside a nested `src/pod/decisions/` directory, reference module-level specs using `../product-spec.okf.md`, `../solution-design.okf.md`, and `../tech-debt.okf.md`.

---

## 1. Context and Problem Statement

The app handles private data: episode text, AI prompts, API keys, and user-generated content. Requirement [`POD-REQ-10`](../01-product/product-spec.okf.md#req-10) mandates that private data stays out of logs and that logs are shared only after user review. Free-text log entries risk leaking tokens, episode content, or user notes into the rolling diagnostic file. A structured event-code approach ensures that only machine-readable identifiers are persisted, while sensitive values are scrubbed or excluded entirely.

---

## 2. Decision Drivers

* **Privacy and data minimization:** Must satisfy [`POD-REQ-10`](../01-product/product-spec.okf.md#req-10) by keeping private data out of logs.
* **Debuggability:** Event codes must be stable and traceable to source locations for support and crash triage.
* **Agent maintainability:** The pattern must be explicit, deterministic, and testable in isolation so that coding agents can enforce it without ambiguity.
* **Operational constraint:** The log file is capped at 32 KB and must survive app restarts without growing unbounded.

---

## 3. Considered Options

1. **Option 1:** Structured event codes with regex validation and automatic scrubbing of known secret patterns.
2. **Option 2:** Free-text log messages with manual review before sharing.
3. **Option 3:** No local logging; rely solely on platform crash reporting.

---

## 4. Decision Outcome

**Chosen Option:** **Option 1 — Structured event codes with regex validation and automatic scrubbing**, because it satisfies [`POD-REQ-10`](../01-product/product-spec.okf.md#req-10) deterministically, prevents secret leakage at write time, and gives coding agents a clear contract to enforce.

### 4.1 Consequences

* **Good (Positive Consequences):**
  * `+` Secrets (Hugging Face tokens, OpenAI keys, Bearer tokens, URL credentials) are redacted before they reach disk.
  * `+` Event codes are validated against a strict pattern (`^[a-z][a-z0-9_]{0,47}$`), preventing injection of arbitrary text.
  * `+` The log format is stable and parseable, supporting automated analysis.
* **Bad (Negative Consequences / Trade-offs):**
  * `-` Developers must define new event codes rather than writing ad-hoc log messages, adding a small amount of upfront work.
* **Resulting Technical Debt (if any):**
  * `~` Not recorded.

### <a id="const-adr-008-01"></a>4.2 Confirmation & Agent Guardrails

> **Mandatory Rules for Coding & Review Agents (`POD-CONST-ADR-008-01`):**
> - **MUST:** Use `AppLogs.record(component, event)` with a component matching `^[A-Za-z][A-Za-z0-9]{0,23}$` and an event code matching `^[a-z][a-z0-9_]{0,47}$`.
> - **MUST NOT:** Pass free-text strings, user content, episode titles, API keys, or any unvalidated string as the `event` parameter.
> - **Automated Verification:** Verified by `DownloadAndLogsTest` and `ErrorEventsTest`.

---

## 5. Pros and Cons of the Options (MADR Deep Dive)

### 5.1 Option 1: Structured event codes with regex validation and automatic scrubbing
* **Description:** Every log entry is composed from a validated component name and a validated event code. The `scrub()` function replaces known secret patterns with `[redacted]` before writing. Stack frames are filtered to app-internal classes only.
* **Pros:**
  * `+` Satisfies [`POD-REQ-10`](../01-product/product-spec.okf.md#req-10) by design.
  * `+` Deterministic: the same input always produces the same log line.
  * `+` Coding agents can enforce the pattern with a simple regex check.
* **Cons:**
  * `-` Requires a new event code for each distinct diagnostic point.

### 5.2 Option 2: Free-text log messages with manual review before sharing
* **Description:** Log messages are written as free text. Before the user shares logs, a review dialog shows the content and the user confirms.
* **Pros:**
  * `+` Zero upfront effort; developers can write any message.
* **Cons:**
  * `-` Fails to prevent secret leakage at write time; relies on the user to catch sensitive data.
  * `-` Violates [`POD-REQ-10`](../01-product/product-spec.okf.md#req-10) because private data can reach disk before review.

### 5.3 Option 3: No local logging; rely solely on platform crash reporting
* **Description:** Remove the local rolling log entirely. Use only `ApplicationExitInfo` for crash detection.
* **Pros:**
  * `+` No risk of local data leakage.
* **Cons:**
  * `-` Loses the ability to diagnose non-crash issues (download failures, AI backend errors, model load problems).
  * `-` Fails to support [`POD-REQ-10`](../01-product/product-spec.okf.md#req-10) and [`POD-REQ-11`](../01-product/product-spec.okf.md#req-11) because there is no structured data to report.
