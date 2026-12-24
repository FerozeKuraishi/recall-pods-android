---
type: decision
title: "POD-ADR-004: Show and Episode Ids Are Never Reused"
description: "MADR (Markdown Any Decision Record) capturing a Business, Architecture, or Technical decision alongside machine-enforceable constraints for coding agents."
resource: "src/pods/"
tags:
  - decision
  - madr
  - adr
  - phase-2
aidlc:
  module_code: "POD"
  decision_id: "POD-ADR-004"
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

# <a id="adr-004"></a>`POD-ADR-004`: Show and Episode Ids Are Never Reused

* **Decision Domain:** `technical`
* **Status:** `accepted`
* **Date:** `2026-12-24`
* **Deciders:** `Claude Opus 5.5 (owner review)`
* **Impacted Code Path (`resource`):** `src/pods/`
* **Supersedes / Superseded By:** `None`

> **Path Convention Note:** When instantiated inside a nested `src/pods/decisions/` directory, reference module-level specs using `../product-spec.okf.md`, `../solution-design.okf.md`, and `../tech-debt.okf.md`.

---

## 1. Context and Problem Statement

SQLite assigns a new row an id one greater than the current maximum. When a show or episode is deleted, the next insert can reuse that id. The player, saved playback positions, summaries, and audio file names all refer to an episode by id. A reused id would silently hand one show's state to another. This decision ensures every show and episode id is new and unique for the lifetime of the database.

---

## 2. Decision Drivers

* **Driver 1 — Correctness:** Episode ids must remain stable so that playback positions, summaries, and file paths never point to the wrong content.
* **Driver 2 — Data Integrity:** A reused id would corrupt the relationship between episodes, their audio files, and their searchable text chunks.
* **Driver 3 — Agent Maintainability:** The pattern must be explicit and deterministic so that coding agents do not accidentally rely on SQLite's default row-id behavior.
* **Driver 4 — Upgrade Safety:** The mechanism must survive database schema upgrades without losing the high-water mark for ids already issued.

---

## 3. Considered Options

1. **Option 1:** Maintain a persistent `id_counters` table that records the highest id ever issued for each table, and use it to assign new ids.
2. **Option 2:** Rely on SQLite's default `INTEGER PRIMARY KEY` behavior (max of existing ids + 1).
3. **Option 3:** Use UUIDs or content hashes as primary keys instead of sequential integers.

---

## 4. Decision Outcome

**Chosen Option:** **Option 1 — Maintain a persistent `id_counters` table**, because it guarantees monotonic id assignment across deletes and upgrades, prevents state leakage between shows and episodes, and keeps the primary keys compact and index-friendly.

### 4.1 Consequences

* **Good (Positive Consequences):**
  * `+` Episode ids are stable for the lifetime of the database, so playback positions, summaries, and file paths never point to the wrong episode.
  * `+` The `sameEpisode` guard in `Store.kt` can reliably check that a saved episode is still the same row (id, showId, and guid all match).
  * `+` The `saveSummary` method can use id + showId + guid as a compound guard, preventing a summary from landing on a reused id after an unsubscribe.
* **Bad (Negative Consequences / Trade-offs):**
  * `-` The `id_counters` table adds one extra query per insert and one extra table to maintain.
  * `-` Ids grow monotonically and are never reclaimed, so a long-lived database with many unsubscribes will have gaps in the id sequence.
* **Resulting Technical Debt (if any):**
  * `~` None recorded.

### <a id="const-adr-004-01"></a>4.2 Confirmation & Agent Guardrails

> **Mandatory Rules for Coding & Review Agents (`POD-CONST-ADR-004-01`):**
> - **MUST:** Use `insertWithNewId` (or the `nextId` helper) for every insert into `shows` or `episodes`. Never rely on SQLite's default row-id assignment for these tables.
> - **MUST NOT:** Delete rows from `id_counters`. The counter for a table must only ever increase.
> - **MUST NOT:** Assume that a deleted episode's id is available for reuse. Any code that checks episode identity must use the `sameEpisode` guard (id + showId + guid).
> - **Automated Verification:** Verified by `EpisodeIdentityTest`.

---

## 5. Pros and Cons of the Options (MADR Deep Dive)

### 5.1 Option 1: Maintain a persistent `id_counters` table
* **Description:** A table `id_counters(name TEXT PRIMARY KEY, last_id INTEGER NOT NULL)` records the highest id ever issued for each logical table. Every insert reads the counter, computes `maxOf(lastIssued, maxPresent, 0L) + 1`, writes the row, and updates the counter.
* **Pros:**
  * `+` Satisfies Driver 1 (correctness) and Driver 2 (data integrity): ids are never reused, so state always belongs to the right episode.
  * `+` Satisfies Driver 3 (agent maintainability): the pattern is explicit in `insertWithNewId` and the `nextId` helper.
  * `+` Satisfies Driver 4 (upgrade safety): the `onUpgrade` path for version 4 seeds the counters from existing rows and leftover audio files.
* **Cons:**
  * `-` One extra query per insert and one extra table.

### 5.2 Option 2: Rely on SQLite's default row-id behavior
* **Description:** Let SQLite assign `INTEGER PRIMARY KEY` values as max(existing) + 1.
* **Pros:**
  * `+` Zero upfront implementation effort.
* **Cons:**
  * `-` Violates Driver 1 and Driver 2: deleting a show or episode frees its ids, and the next insert reuses them, silently handing one show's state to another.

### 5.3 Option 3: Use UUIDs or content hashes as primary keys
* **Description:** Replace sequential integer ids with globally unique strings.
* **Pros:**
  * `+` Ids are unique across all time without a counter table.
* **Cons:**
  * `-` Larger primary keys increase index size and slow down joins and lookups.
  * `-` Breaks existing code that treats ids as `Long` values.
  * `-` Not recorded as considered in the codebase; the `id_counters` approach was chosen instead.
