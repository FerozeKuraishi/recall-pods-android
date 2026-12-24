---
type: decision
title: "POD-ADR-003: BM25 Keyword Search Over Pages of Chunks, No Embeddings"
description: "MADR (Markdown Any Decision Record) capturing a Business, Architecture, or Technical decision alongside machine-enforceable constraints for coding agents."
resource: "src/pod/"
tags:
  - decision
  - madr
  - adr
  - phase-2
aidlc:
  module_code: "POD"
  decision_id: "POD-ADR-003"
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

# <a id="adr-003"></a>`POD-ADR-003`: BM25 Keyword Search Over Pages of Chunks, No Embeddings

* **Decision Domain:** `technical`
* **Status:** `accepted`
* **Date:** `2026-12-24`
* **Deciders:** `Owner / Claude Opus 5.5 (reviewer)`
* **Impacted Code Path (`resource`):** `src/pod/`
* **Supersedes / Superseded By:** `None`

> **Path Convention Note:** When instantiated inside a nested `src/pod/decisions/` directory, reference module-level specs using `../product-spec.okf.md`, `../solution-design.okf.md`, and `../tech-debt.okf.md`.

---

## 1. Context and Problem Statement

The app must answer questions from episodes stored on the phone (`POD-REQ-05`). The retrieval step needs to find the most relevant transcript chunks for a user's question without depending on a server or an embedding model. The decision is whether to use a classical keyword-ranking algorithm (BM25) or a vector-embedding approach (e.g., cosine similarity over dense vectors) for this retrieval. The implementation in `ai/Transcripts.kt` and `ai/Features.kt` shows that BM25 was chosen and that the search reads chunks from the database one page at a time, scoring on CPU threads, never on the main thread.

---

## 2. Decision Drivers

* **Driver 1 — On-device, no extra model:** BM25 requires no embedding model, no vector index, and no additional storage. It runs on the CPU with negligible memory overhead, fitting the constraint that the app is not in production and must work on a phone with limited resources.
* **Driver 2 — Deterministic and testable:** BM25 scoring is a pure function of term frequency, document frequency, and document length. It can be unit-tested without mocking an embedding service or a vector store.
* **Driver 3 — Memory-bounded retrieval:** The `Bm25.Scorer` class scores documents one at a time, keeping only term counts for matching documents. The `Ask.retrieve` function pages through the database in chunks of 2000, so a large library never has to be in memory at once.
* **Driver 4 — Simplicity and zero infrastructure:** No vector database, no embedding pipeline, no model download for retrieval. The entire search is implemented in ~120 lines of Kotlin in `ai/Transcripts.kt`.

---

## 3. Considered Options

1. **Option 1:** BM25 keyword search over pages of chunks, no embeddings
2. **Option 2:** Dense vector embeddings with cosine similarity (requires an embedding model on-device or server-side)
3. **Option 3:** SQLite FTS5 full-text search (relies on Android's built-in FTS engine)

---

## 4. Decision Outcome

**Chosen Option:** **Option 1 — BM25 keyword search over pages of chunks, no embeddings**, because it satisfies all four drivers: zero extra model cost, deterministic scoring, bounded memory via paging, and no infrastructure dependency.

### 4.1 Consequences

* **Good (Positive Consequences):**
  * `+` No embedding model to download, store, or run. Saves device storage and battery.
  * `+` Retrieval is fully deterministic and can be unit-tested in isolation (see `TranscriptsTest`, `FollowUpTest`).
  * `+` Memory usage is bounded: the `Scorer` class processes documents one at a time and discards non-matching term counts.
  * `+` The paged retrieval in `Ask.retrieve` reads from the database in pages of 2000, keeping the working set small.
* **Bad (Negative Consequences / Trade-offs):**
  * `-` BM25 cannot match on semantic similarity. A query for "car" will not find a chunk that says "automobile" unless the exact word appears.
  * `-` Stop-word filtering is hardcoded in a small set; domain-specific stop words may need manual tuning.
* **Resulting Technical Debt (if any):**
  * `~` Semantic search is planned in PLAN.md phases 2–5 and not built. Tracked as a gap in the evidence map.

### <a id="const-adr-003-01"></a>4.2 Confirmation & Agent Guardrails

> **Mandatory Rules for Coding & Review Agents (`POD-CONST-ADR-003-01`):**
> - **MUST:** Use `Bm25.Scorer` for all keyword retrieval over transcript chunks. Score on `Dispatchers.Default`, read from the database on `Dispatchers.IO`, never on the main thread.
> - **MUST NOT:** Introduce an embedding model, vector index, or cosine-similarity retrieval path without a new ADR that supersedes this one.
> - **MUST NOT:** Load all chunks into memory at once. Always page through the database using the `afterEpisode`/`afterId` cursor pattern shown in `Ask.retrieve`.
> - **Automated Verification:** Verified by `TranscriptsTest`, `FollowUpTest`, and `PromptBudgetTest`.

---

## 5. Pros and Cons of the Options (MADR Deep Dive)

### 5.1 Option 1: BM25 keyword search over pages of chunks, no embeddings
* **Description:** A classical information-retrieval ranking function (BM25) applied to transcript chunks stored in the local database. Chunks are read page by page, scored on CPU threads, and the top-K results are returned.
* **Pros:**
  * `+` Satisfies Driver 1 (no extra model), Driver 2 (deterministic, testable), Driver 3 (bounded memory), Driver 4 (zero infrastructure).
  * `+` Implemented in ~120 lines of pure Kotlin with no external dependencies.
  * `+` The `Scorer` class allows streaming document evaluation without holding the full corpus in memory.
* **Cons:**
  * `-` No semantic matching. Synonyms and paraphrases are not found unless the exact query terms appear in the chunk.

### 5.2 Option 2: Dense vector embeddings with cosine similarity
* **Description:** Each chunk is embedded into a dense vector using a model (e.g., a small sentence-transformer). At query time, the question is embedded and the nearest chunks are found by cosine similarity.
* **Pros:**
  * `+` Can match on semantic similarity, finding relevant content even when exact words differ.
* **Cons:**
  * `-` Requires an embedding model on-device or a server call, adding storage, latency, and a dependency.
  * `-` Violates Driver 1 (extra model) and Driver 4 (infrastructure).
  * `-` Embedding quality varies by model; introduces non-determinism into retrieval.

### 5.3 Option 3: SQLite FTS5 full-text search
* **Description:** Use Android's built-in SQLite FTS5 virtual table to index transcript text and query it with BM25 ranking provided by the engine.
* **Pros:**
  * `+` Zero upfront implementation effort for the ranking algorithm itself.
  * `+` Built into Android, no extra library.
* **Cons:**
  * `-` Less control over tokenization, stop words, and scoring parameters (k1, b).
  * `-` FTS5 availability and behavior can vary across Android versions and device manufacturers.
  * `-` Does not naturally support the paged, streaming scoring pattern that keeps memory bounded for large libraries.
