---
type: decision
title: "POD-ADR-006: Models Are Pinned to a Revision and Checked with SHA-256"
description: "MADR (Markdown Any Decision Record) capturing a Business, Architecture, or Technical decision alongside machine-enforceable constraints for coding agents."
resource: "src/pods/"
tags:
  - decision
  - madr
  - adr
  - phase-2
aidlc:
  module_code: "POD"
  decision_id: "POD-ADR-006"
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

# <a id="adr-006"></a>`POD-ADR-006`: Models Are Pinned to a Revision and Checked with SHA-256

* **Decision Domain:** `technical`
* **Status:** `accepted`
* **Date:** `2026-12-24`
* **Deciders:** `Owner / Claude Opus 5.5 (review) / qwen4:35b-a3b (implementation)`
* **Impacted Code Path (`resource`):** `src/pods/`
* **Supersedes / Superseded By:** `None`

> **Path Convention Note:** When instantiated inside a nested `src/pods/decisions/` directory, reference module-level specs using `../product-spec.okf.md`, `../solution-design.okf.md`, and `../tech-debt.okf.md`.

---

## 1. Context and Problem Statement

The app downloads large on-device language model files (up to ~3.5 GB) from Hugging Face. A mutable branch reference or an unchecked download can silently deliver a different file than the one the app expects, breaking inference or corrupting local state. Requirement [`POD-REQ-07`](../01-product/product-spec.okf.md#req-07) mandates that downloads resume and are checked before use. The decision is how to guarantee that the file on disk is the exact artifact the catalog declares.

---

## 2. Decision Drivers

* **Driver 1 — Correctness / Integrity:** The file the runtime loads must be byte-identical to the published artifact. A silent substitution would produce wrong or unsafe AI output.
* **Driver 2 — Resumability:** Downloads can be interrupted on mobile networks. The integrity check must work correctly whether the file arrived in one pass or was resumed via HTTP Range.
* **Driver 3 — Agent Maintainability:** The pattern must be deterministic and testable in isolation so that coding agents can add new models without introducing integrity gaps.
* **Driver 4 — User Trust:** A corrupted or tampered model file must be detected and rejected, not loaded.

---

## 3. Considered Options

1. **Option 1:** Pin each model to an immutable commit-hash revision URL and verify the downloaded file against a SHA-256 checksum stored in the catalog.
2. **Option 2:** Pin to a mutable branch/tag URL and rely on the server's `Content-Length` header alone.
3. **Option 3:** Skip checksums entirely and trust the runtime to fail gracefully on a corrupt file.

---

## 4. Decision Outcome

**Chosen Option:** **Option 1 — Pin to an immutable revision URL and verify with SHA-256**, because it satisfies Drivers 1, 2 and 4 simultaneously: the URL cannot drift, the checksum catches any corruption or substitution, and the pattern is explicit enough for agents to replicate.

### 4.1 Consequences

* **Good (Positive Consequences):**
  * `+` Every built-in model with a download URL uses a commit-hash path (e.g. `resolve/c6a1202a…`), so the artifact is immutable.
  * `+` The `ModelSpec` data class carries `sha256` and `sizeBytes`; `Net.download()` verifies the checksum before renaming the `.part` file to its final name.
  * `+` A `.verified` marker file records the checksum, size and timestamp so that post-download integrity can be re-checked cheaply without re-hashing.
  * `+` `ModelCatalog.verifyNow()` provides a fallback full hash for files that predate the marker system.
* **Bad (Negative Consequences / Trade-offs):**
  * `-` Updating a model requires changing the revision URL, `sizeBytes` and `sha256` together; forgetting any one field breaks verification.
  * `-` Hashing a multi-gigabyte file is slow on low-end devices; the fallback `verifyNow()` path is only triggered on failure, not on every launch.
* **Resulting Technical Debt (if any):**
  * `~` Granite 4.0 1B has `downloadUrl = null` and no `sha256`; it is import-only until a published revision is available.

### <a id="const-adr-006-01"></a>4.2 Confirmation & Agent Guardrails

> **Mandatory Rules for Coding & Review Agents (`POD-CONST-ADR-006-01`):**
> - **MUST:** Every `ModelSpec` that has a `downloadUrl` pointing at Hugging Face must use a commit-hash revision path (not a branch or tag name) and must carry a non-null `sha256` field.
> - **MUST NOT:** Load a model file at runtime without first confirming it passes `ModelCatalog.isVerified()` or `ModelCatalog.verifyNow()`.
> - **MUST NOT:** Remove or bypass the `expectedSha256` parameter in `Net.download()` for any built-in model.
> - **Automated Verification:** Verified by `GraniteCatalogTest` and `AiUtilsTest` (see evidence map §2, `POD-REQ-07`).

---

## 5. Pros and Cons of the Options (MADR Deep Dive)

### 5.1 Option 1: Pin to an immutable revision URL and verify with SHA-256
* **Description:** Each model's `downloadUrl` contains a full commit hash (e.g. `resolve/c6a1202a829ddd234650c1adaebfa7215c935c8b/…`). The catalog stores the expected SHA-256. `Net.download()` computes the hash of the completed `.part` file and deletes it if it does not match.
* **Pros:**
  * `+` Satisfies Driver 1 (integrity) and Driver 4 (user trust) completely.
  * `+` Satisfies Driver 2 (resumability) because the checksum is computed after all bytes arrive, regardless of how many Range requests were needed.
  * `+` Satisfies Driver 3 (agent maintainability) — the pattern is a single data class field and one verification call.
* **Cons:**
  * `-` Adding a new model requires the author to look up the commit hash and compute the checksum manually.

### 5.2 Option 2: Pin to a mutable branch/tag URL and rely on Content-Length
* **Description:** Use a branch or tag URL and trust the server's `Content-Length` header to detect truncation.
* **Pros:**
  * `+` Simpler catalog entries; no checksum to maintain.
* **Cons:**
  * `-` Violates Driver 1 — a branch can be force-pushed, changing the file without notice.
  * `-` `Content-Length` does not detect content substitution or bit-rot.

### 5.3 Option 3: Skip checksums and trust the runtime
* **Description:** Do not verify downloads; let the inference runtime fail on a corrupt file.
* **Pros:**
  * `+` Zero upfront implementation effort.
* **Cons:**
  * `-` Fails to solve [`POD-REQ-07`](../01-product/product-spec.okf.md#req-07), which requires that downloads are checked before use.
  * `-` A corrupt 3 GB file wastes the user's time and data before the failure surfaces.
