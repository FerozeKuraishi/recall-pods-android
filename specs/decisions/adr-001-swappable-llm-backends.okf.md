---
type: decision
title: "POD-ADR-001: One LlmBackend Interface, Three Runtimes"
description: "MADR (Markdown Any Decision Record) capturing a Business, Architecture, or Technical decision alongside machine-enforceable constraints for coding agents."
resource: "src/pod/"
tags:
  - decision
  - madr
  - adr
  - phase-2
aidlc:
  module_code: "POD"
  decision_id: "POD-ADR-001"
  domain: "architecture"
  status: "accepted"
  date: "2026-11-15"
generated:
  by: "agent/qwen4-35b-a3b"
  at: "2026-12-24T18:00:00Z"
sources:
  - resource: "../01-product/product-spec.okf.md"
    description: "Upstream product requirements and business invariants"
  - resource: "./solution-design.okf.md"
    description: "Module solution architecture"
---

# <a id="adr-001"></a>`POD-ADR-001`: One LlmBackend Interface, Three Runtimes

* **Decision Domain:** `architecture`
* **Status:** `accepted`
* **Date:** `2026-11-15`
* **Deciders:** `Owner`
* **Impacted Code Path (`resource`):** `src/pod/`
* **Supersedes / Superseded By:** `None`

> **Path Convention Note:** When instantiated inside a nested `src/pod/decisions/` directory, reference module-level specs using `../product-spec.okf.md`, `../solution-design.okf.md`, and `../tech-debt.okf.md`.

---

## 1. Context and Problem Statement

The app must let the listener choose where AI runs (POD-REQ-06) and must send keys and episode text only to the server the listener chose (POD-REQ-09). Three fundamentally different inference runtimes are needed: Android AICore (MLKit GenAI), LiteRT-LM for on-device file-backed models, and a local HTTP server for user-hosted endpoints. Each runtime has different lifecycle, capability, and failure characteristics. Without a single contract, every feature (Summarizer, Ask, Discover) would need runtime-specific branching, coupling business logic to infrastructure. The decision requires a provider-agnostic interface so that runtimes are interchangeable at the call site.

---

## 2. Decision Drivers

* **Driver 1 — Business / Value:** Must support POD-REQ-06 (let the listener choose where AI runs) and POD-REQ-09 (send keys and episode text only to the server the listener chose).
* **Driver 2 — Quality Attribute / NFR:** Must allow runtime switching without recompilation or feature-level code changes.
* **Driver 3 — Operational / Delivery Constraint:** Must work on devices that lack AICore, on devices that lack sufficient RAM for file-backed models, and on devices where the user runs a local server.
* **Driver 4 — Agent Maintainability:** Pattern must be explicit, deterministic, and testable in isolation. Each runtime implementation can be tested against the same contract.

---

## 3. Considered Options

1. **Option 1:** Single `LlmBackend` interface with three implementations (`MlKitGenAiBackend`, `LiteRtLmBackend`, `LocalHttpBackend`), selected at runtime by `AiRuntime`.
2. **Option 2:** Separate feature-level code paths for each runtime, with conditional branching in Summarizer, Ask, and Discover.
3. **Option 3:** Abstract factory or service-locator pattern with runtime discovery at build time, excluding unused runtimes from the APK.

---

## 4. Decision Outcome

**Chosen Option:** **Option 1 — Single `LlmBackend` interface with three implementations**, because it satisfies all four drivers: features call one contract, runtimes are interchangeable, the listener can switch at runtime, and each implementation is independently testable.

### 4.1 Consequences

* **Good (Positive Consequences):**
  * `+` Features (Summarizer, Ask, Discover) depend only on `LlmBackend`, never on a concrete runtime.
  * `+` Adding a fourth runtime requires only a new implementation of the interface and a new `RuntimeKind` enum entry.
  * `+` `AiRuntime` centralizes backend selection, lifecycle, crash-guard recovery, and settings-change detection in one place.
* **Bad (Negative Consequences / Trade-offs):**
  * `-` All three runtime implementations ship in every APK; unused runtimes add binary size.
  * `-` The `LlmBackend` interface must be designed to accommodate the lowest common denominator of capabilities across runtimes (e.g., `contextTokens` is a property, not a capability query).
* **Resulting Technical Debt (if any):**
  * `~` Not recorded.

### <a id="const-adr-001-01"></a>4.2 Confirmation & Agent Guardrails

> **Mandatory Rules for Coding & Review Agents (`POD-CONST-ADR-001-01`):**
> - **MUST:** All AI feature code (Summarizer, Ask, Discover) must interact with inference only through the `LlmBackend` interface or through `AiRuntime` methods that return `LlmBackend`-derived results.
> - **MUST NOT:** Feature code must not import or reference concrete backend classes (`MlKitGenAiBackend`, `LiteRtLmBackend`, `LocalHttpBackend`) directly.
> - **Automated Verification:** Not recorded.

---

## 5. Pros and Cons of the Options (MADR Deep Dive)

### 5.1 Option 1: Single `LlmBackend` interface with three implementations

* **Description:** A Kotlin interface `LlmBackend` defines `status()`, `streamComplete()`, `unload()`, and metadata properties. Three classes implement it. `AiRuntime` selects the correct implementation based on the active `ModelSpec.runtime` field and manages lifecycle (unload old, create new) under a mutex.
* **Pros:**
  * `+` Satisfies Driver 1 (POD-REQ-06, POD-REQ-09) — the listener can switch runtimes at any time through settings.
  * `+` Satisfies Driver 4 — each implementation is testable in isolation against the same contract.
* **Cons:**
  * `-` All runtimes ship in every build; no build-time exclusion of unused code.

### 5.2 Option 2: Separate feature-level code paths per runtime

* **Description:** Each feature (Summarizer, Ask, Discover) contains conditional logic to call the correct runtime API directly.
* **Pros:**
  * `+` No abstraction layer; each code path is explicit.
* **Cons:**
  * `-` Violates Driver 4 — every feature must be updated when a runtime changes.
  * `-` Violates Driver 2 — switching runtimes requires changes in multiple feature files.

### 5.3 Option 3: Abstract factory with build-time runtime exclusion

* **Description:** A build variant or Gradle plugin excludes runtime implementations not needed for a given build, reducing APK size.
* **Pros:**
  * `+` Smaller APK per build variant.
* **Cons:**
  * `-` Adds build complexity for a pre-production app with no recorded delivery constraint requiring it.
  * `-` Does not satisfy Driver 1 — the listener cannot switch runtimes at runtime if the code is excluded at build time.
