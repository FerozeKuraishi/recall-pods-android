---
type: decision
title: "POD-ADR-007: Each AI Job Stays on One Backend; Keys Are Tied to an Origin"
description: "MADR (Markdown Any Decision Record) capturing a Business, Architecture, or Technical decision alongside machine-enforceable constraints for coding agents."
resource: "src/pods/"
tags:
  - decision
  - madr
  - adr
  - phase-2
aidlc:
  module_code: "POD"
  decision_id: "POD-ADR-007"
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

# <a id="adr-007"></a>`POD-ADR-007`: Each AI Job Stays on One Backend; Keys Are Tied to an Origin

* **Decision Domain:** `architecture`
* **Status:** `accepted`
* **Date:** `2026-12-24`
* **Deciders:** `Owner / Claude Opus 5.5 (review)`
* **Impacted Code Path (`resource`):** `src/pods/`
* **Supersedes / Superseded By:** `None`

> **Path Convention Note:** When instantiated inside a nested `src/pods/decisions/` directory, reference module-level specs using `../product-spec.okf.md`, `../solution-design.okf.md`, and `../tech-debt.okf.md`.

---

## 1. Context and Problem Statement

The app supports three AI runtimes (ML Kit GenAI, LiteRT-LM, and a remote HTTP model server) and lets the listener switch between them at any time. A job that starts under one backend must not silently migrate to another if the user changes settings mid-stream. Separately, an API key entered for one server address must never be sent to a different address, which would leak credentials. These two concerns together require an architectural decision about how jobs are scoped and how keys are bound to origins. This decision satisfies [`POD-REQ-06`](../01-product/product-spec.okf.md#req-06) and [`POD-REQ-09`](../01-product/product-spec.okf.md#req-09).

---

## 2. Decision Drivers

* **Privacy / Security:** Keys and episode text must reach only the server the listener chose, never a different origin. This is the core of [`POD-REQ-09`](../01-product/product-spec.okf.md#req-09).
* **Determinism / Correctness:** A running job must not switch backends mid-stream, which would produce garbled or lost output and confuse the user.
* **User Control:** The listener must be able to change settings at any time without corrupting an in-flight job; the job should stop cleanly instead.
* **Agent Maintainability:** The pattern must be explicit and testable in isolation so that coding agents can verify it without running the full app.

---

## 3. Considered Options

1. **Option 1:** Pin each job to the backend that was active when it started; abort the job if settings change mid-stream. Tie each API key to the exact origin it was entered for and refuse to send it elsewhere.
2. **Option 2:** Let jobs follow the current backend setting in real time, switching mid-stream if the user changes the model. Send keys to any server the user has configured.
3. **Option 3:** No scoping at all; use a single global backend reference and a single global key field with no origin binding.

---

## 4. Decision Outcome

**Chosen Option:** **Option 1 — Pin each job to its starting backend; tie keys to an origin**, because it satisfies the privacy requirement [`POD-REQ-09`](../01-product/product-spec.okf.md#req-09), prevents garbled output from mid-stream backend switches, and gives the user a clear, predictable contract: changing settings stops the current job rather than silently redirecting it.

### 4.1 Consequences

* **Good (Positive Consequences):**
  * `+` An API key can never leak to a different server address, even if the user changes the URL setting while a job is running.
  * `+` A job always completes against one consistent backend, so output is coherent.
  * `+` The `AiSession` object and `ServerPolicy.target()` give coding agents a single, testable boundary to verify.
* **Bad (Negative Consequences / Trade-offs):**
  * `-` If the user changes settings during a long job, the job throws `AiSettingsChanged` and the user must retry. This is intentional but adds a user-visible interruption.
  * `-` Keys entered before the origin-binding rule was added have no stored origin and are never sent; the user must re-enter them.
* **Resulting Technical Debt (if any):**
  * `~` Not recorded.

### <a id="const-adr-007-01"></a>4.2 Confirmation & Agent Guardrails

> **Mandatory Rules for Coding & Review Agents (`POD-CONST-ADR-007-01`):**
> - **MUST:** Every AI job must obtain its backend through `AiRuntime.session()`, which returns an `AiSession` that checks the generation counter before each call.
> - **MUST:** Every outgoing request to a model server must pass through `ServerPolicy.target()`, which validates the address and refuses to attach a key whose origin does not match.
> - **MUST NOT:** Call `LlmBackend` methods directly without going through an `AiSession`; bypass `ServerPolicy` when constructing request headers or URLs.
> - **Automated Verification:** Verified by `ServerPolicyTest` (origin binding, loopback/home-network rules, key rejection).

---

## 5. Pros and Cons of the Options (MADR Deep Dive)

### 5.1 Option 1: Pin each job to its starting backend; tie keys to an origin
* **Description:** `AiRuntime.session()` captures the current generation counter and the active backend at the moment the job starts. The returned `AiSession` checks the counter before every call and throws `AiSettingsChanged` if it has moved. `ServerPolicy.target()` compares the stored key origin against the resolved origin of the current URL and throws `ServerBlocked` if they differ.
* **Pros:**
  * `+` Satisfies [`POD-REQ-09`](../01-product/product-spec.okf.md#req-09) (keys and text go only to the chosen server).
  * `+` Satisfies [`POD-REQ-06`](../01-product/product-spec.okf.md#req-06) (the listener chooses where AI runs, and the choice is honored for the duration of a job).
  * `+` Deterministic: a job either completes against one backend or stops with a clear error.
* **Cons:**
  * `-` A settings change during a long job causes an interruption the user must retry.

### 5.2 Option 2: Let jobs follow the current backend in real time
* **Description:** Each call to the backend reads the latest settings, so a mid-stream settings change redirects subsequent chunks to a different model or server.
* **Pros:**
  * `+` The user can switch models without losing in-progress work.
* **Cons:**
  * `-` Output can be garbled if the context window or tokenizer differs between backends.
  * `-` Violates [`POD-REQ-09`](../01-product/product-spec.okf.md#req-09) if the new backend has a different key or origin.

### 5.3 Option 3: No scoping; single global backend and key
* **Description:** Use a mutable global reference for the backend and a single key field with no origin check.
* **Pros:**
  * `+` Zero upfront implementation effort.
* **Cons:**
  * `-` Fails to solve the problem in [`product-spec.okf.md`](../01-product/product-spec.okf.md). Keys can leak to unintended servers. Jobs can produce incoherent output.
