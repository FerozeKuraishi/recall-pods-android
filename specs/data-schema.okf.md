---
type: data-schema
title: "Recall Pods (POD) — Database & Data Model Specification"
description: "SQLite schema version 4: every table, column, index and migration, reconstructed from Store.kt."
resource: "app/src/main/java/app/recall/pods/data/"
tags:
  - data-schema
  - table
  - database
  - er-diagram
  - phase-2
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "draft"
generated:
  by: "agent/qwen4-35b-a3b"
  at: "2026-12-24T18:00:00Z"
sources:
  - resource: "../01-product/product-spec.okf.md"
    description: "Upstream business invariants and requirements"
  - resource: "./solution-design.okf.md"
    description: "Module solution architecture and NFRs"
  - resource: "./interface-contract.okf.md"
    description: "API idempotency and event outbox contracts"
---

# Recall Pods (POD) — Database & Data Model Specification

> **Conditional Template Note:** Omit this file in modules that do not own persistent database state (see Minimal Profile in [`aidlc-workflow.okf.md`](../aidlc-workflow.okf.md)).
>
> **Data Governance Rules for Agents:**
> 1. **Zero Unindexed Foreign Keys or Tenant Queries:** Every query in `src/<module>/` MUST filter by `tenant_id` and hit a documented composite index.
> 2. **Backward-Compatible Migrations Only (Expand & Contract):** Never drop or rename a column in the same release that removes code references.
> 3. **PII Redaction:** Columns marked `PII / Confidential` below MUST NEVER be serialized into logs, error messages, or unencrypted analytics streams.

---

## <a id="er-diagram"></a>1. Entity-Relationship Model (ER Diagram)

```mermaid
erDiagram
    shows ||--o{ episodes : "contains"
    episodes ||--o{ chunks : "has text"
    id_counters ||--o| shows : "tracks last id"
    id_counters ||--o| episodes : "tracks last id"

    shows {
        INTEGER id PK "Never reused (POD-ADR-004)"
        TEXT title "NOT NULL"
        TEXT author "NOT NULL DEFAULT ''"
        TEXT feed_url "NOT NULL UNIQUE"
        TEXT art_url "Nullable"
        INTEGER keep_latest "NOT NULL DEFAULT 3"
        INTEGER auto_delete "NOT NULL DEFAULT 1"
        INTEGER added_at "NOT NULL"
    }

    episodes {
        INTEGER id PK "Never reused (POD-ADR-004)"
        INTEGER show_id FK "NOT NULL, ON DELETE CASCADE"
        TEXT guid "NOT NULL"
        TEXT title "NOT NULL"
        INTEGER pub_ts "NOT NULL"
        TEXT audio_url "NOT NULL"
        INTEGER duration_s "NOT NULL DEFAULT 0"
        TEXT description "NOT NULL DEFAULT ''"
        TEXT art_url "Nullable"
        TEXT file_path "Nullable"
        INTEGER played "NOT NULL DEFAULT 0"
        INTEGER played_at "Nullable"
        INTEGER kept "NOT NULL DEFAULT 0"
        INTEGER position_ms "NOT NULL DEFAULT 0"
        TEXT transcript_url "Nullable"
        INTEGER has_transcript "NOT NULL DEFAULT 0"
        TEXT summary "Nullable"
        INTEGER downloaded_at "Nullable"
        INTEGER auto_download_blocked "NOT NULL DEFAULT 0"
        TEXT text_source "NOT NULL DEFAULT 'NONE'"
        TEXT transcription_status "NOT NULL DEFAULT 'NONE'"
    }

    chunks {
        INTEGER id PK
        INTEGER episode_id FK "NOT NULL, ON DELETE CASCADE"
        REAL start_s "NOT NULL"
        TEXT text "NOT NULL"
    }

    id_counters {
        TEXT name PK
        INTEGER last_id "NOT NULL"
    }
```

---

## 2. Authoritative Table Specifications & Column Dictionaries

### <a id="tbl-01"></a>`POD-TBL-01`: `shows`

* **Primary Purpose:** One row per podcast subscription ([`POD-REQ-01`](../01-product/product-spec.okf.md#req-01)).
* **Retention & Classification:** Lifetime of subscription | `Internal`

| Column Name | Data Type | Nullable | Default | Constraints / Invariants | Sensitivity | Description |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | `NOT NULL` | — | `PRIMARY KEY`; assigned by `insertWithNewId`, never reused ([`POD-ADR-004`](../evidence-map.okf.md#decisions)) | `None` | Globally unique show identifier |
| `title` | `TEXT` | `NOT NULL` | — | — | `None` | Podcast title from feed |
| `author` | `TEXT` | `NOT NULL` | `''` | — | `None` | Feed author string |
| `feed_url` | `TEXT` | `NOT NULL` | — | `UNIQUE` | `None` | RSS feed URL; prevents duplicate subscriptions |
| `art_url` | `TEXT` | `NULL` | `NULL` | — | `None` | Show artwork URL |
| `keep_latest` | `INTEGER` | `NOT NULL` | `3` | `CHECK` enforced in Kotlin (`>= 0` or `Retention.ALL_EPISODES` which is `-1`) | `None` | Number of newest episodes to keep; `-1` means all |
| `auto_delete` | `INTEGER` | `NOT NULL` | `1` | Stored as `0` or `1` | `None` | When `1`, episodes may be auto-deleted after cleanup |
| `added_at` | `INTEGER` | `NOT NULL` | — | Set to `System.currentTimeMillis()` on insert | `None` | Subscription timestamp (epoch millis) |

---

### <a id="tbl-02"></a>`POD-TBL-02`: `episodes`

* **Primary Purpose:** One row per episode; tracks download, playback, and text state ([`POD-REQ-01`](../01-product/product-spec.okf.md#req-01), [`POD-REQ-02`](../01-product/product-spec.okf.md#req-02), [`POD-REQ-03`](../01-product/product-spec.okf.md#req-03)).
* **Retention & Classification:** Lifetime of subscription | `Internal`

| Column Name | Data Type | Nullable | Default | Constraints / Invariants | Sensitivity | Description |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | `NOT NULL` | — | `PRIMARY KEY`; assigned by `insertWithNewId`, never reused ([`POD-ADR-004`](../evidence-map.okf.md#decisions)) | `None` | Globally unique episode identifier |
| `show_id` | `INTEGER` | `NOT NULL` | — | `REFERENCES shows(id) ON DELETE CASCADE` | `None` | Owning show |
| `guid` | `TEXT` | `NOT NULL` | — | `UNIQUE(show_id, guid)` | `None` | Feed-supplied episode identifier |
| `title` | `TEXT` | `NOT NULL` | — | — | `None` | Episode title |
| `pub_ts` | `INTEGER` | `NOT NULL` | — | — | `None` | Publication timestamp (epoch millis) |
| `audio_url` | `TEXT` | `NOT NULL` | — | — | `None` | Enclosure URL from feed |
| `duration_s` | `INTEGER` | `NOT NULL` | `0` | — | `None` | Duration in seconds |
| `description` | `TEXT` | `NOT NULL` | `''` | — | `None` | Episode description / show notes |
| `art_url` | `TEXT` | `NULL` | `NULL` | — | `None` | Episode artwork URL |
| `file_path` | `TEXT` | `NULL` | `NULL` | Set when downloaded; cleared when file removed | `None` | Local file path of downloaded audio |
| `played` | `INTEGER` | `NOT NULL` | `0` | Stored as `0` or `1` | `None` | Whether the episode has been played |
| `played_at` | `INTEGER` | `NULL` | `NULL` | Set when `played` becomes `1`; cleared when reset | `None` | Timestamp of play completion (epoch millis) |
| `kept` | `INTEGER` | `NOT NULL` | `0` | Stored as `0` or `1` | `None` | User-pinned; prevents auto-deletion ([`POD-REQ-02`](../01-product/product-spec.okf.md#req-02)) |
| `position_ms` | `INTEGER` | `NOT NULL` | `0` | — | `None` | Last playback position in milliseconds ([`POD-REQ-03`](../01-product/product-spec.okf.md#req-03)) |
| `transcript_url` | `TEXT` | `NULL` | `NULL` | — | `None` | Feed-supplied transcript URL |
| `has_transcript` | `INTEGER` | `NOT NULL` | `0` | Stored as `0` or `1`; updated by `replaceChunks` | `None` | Whether searchable text chunks exist |
| `summary` | `TEXT` | `NULL` | `NULL` | Saved via `saveSummary` which checks `(id, show_id, guid)` ([`POD-REQ-04`](../01-product/product-spec.okf.md#req-04)) | `None` | AI-generated episode summary |
| `downloaded_at` | `INTEGER` | `NULL` | `NULL` | Set when file is saved; cleared when file removed | `None` | Download timestamp (epoch millis) |
| `auto_download_blocked` | `INTEGER` | `NOT NULL` | `0` | Stored as `0` or `1`; set to `1` after file deletion | `None` | Prevents re-download of a purged episode |
| `text_source` | `TEXT` | `NOT NULL` | `'NONE'` | `CHECK` in Kotlin: one of `NONE`, `SHOW_NOTES`, `FEED_TRANSCRIPT`, `LOCAL_STT` | `None` | Origin of searchable text ([`POD-REQ-05`](../01-product/product-spec.okf.md#req-05)) |
| `transcription_status` | `TEXT` | `NOT NULL` | `'NONE'` | `CHECK` in Kotlin: one of `NONE`, `QUEUED`, `RUNNING`, `DONE`, `FAILED` | `None` | On-device transcription state |

---

### <a id="tbl-03"></a>`POD-TBL-03`: `chunks`

* **Primary Purpose:** Searchable text segments for BM25 keyword search ([`POD-ADR-003`](../evidence-map.okf.md#decisions), [`POD-REQ-05`](../01-product/product-spec.okf.md#req-05)).
* **Retention & Classification:** Lifetime of episode | `Internal`

| Column Name | Data Type | Nullable | Default | Constraints / Invariants | Sensitivity | Description |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | `NOT NULL` | — | `PRIMARY KEY` (SQLite auto-rowid) | `None` | Unique chunk identifier |
| `episode_id` | `INTEGER` | `NOT NULL` | — | `REFERENCES episodes(id) ON DELETE CASCADE` | `None` | Owning episode |
| `start_s` | `REAL` | `NOT NULL` | — | — | `None` | Start time in seconds within the episode |
| `text` | `TEXT` | `NOT NULL` | — | — | `None` | Searchable text content of this chunk |

---

### <a id="tbl-04"></a>`POD-TBL-04`: `id_counters`

* **Primary Purpose:** Guarantees that show and episode ids are never reused, even after deletion ([`POD-ADR-004`](../evidence-map.okf.md#decisions)).
* **Retention & Classification:** Permanent | `Internal`

| Column Name | Data Type | Nullable | Default | Constraints / Invariants | Sensitivity | Description |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `name` | `TEXT` | `NOT NULL` | — | `PRIMARY KEY` | `None` | Table name the counter tracks (`"shows"` or `"episodes"`) |
| `last_id` | `INTEGER` | `NOT NULL` | — | — | `None` | Highest id ever issued for the tracked table |

---

## 3. Indexing & Access Patterns

| Index Name | Table | Columns | Type | Target Query / Access Pattern |
| :--- | :--- | :--- | :--- | :--- |
| *(implicit PK)* | `shows` | `(id)` | `INTEGER PRIMARY KEY` | Primary key lookup by show id |
| *(implicit UNIQUE)* | `shows` | `(feed_url)` | `UNIQUE` | Duplicate subscription check (`isSubscribed`) |
| `idx_ep_show_pub` | `episodes` | `(show_id, pub_ts DESC)` | `B-Tree` | Episode list per show, newest first ([`POD-REQ-01`](../01-product/product-spec.okf.md#req-01)) |
| *(implicit UNIQUE)* | `episodes` | `(show_id, guid)` | `UNIQUE` | Upsert deduplication (`upsertEpisodes`) |
| `idx_chunks_ep` | `chunks` | `(episode_id)` | `B-Tree` | Chunk retrieval per episode; also supports paged search via row-value seek on `(episode_id, id)` |
| *(implicit PK)* | `id_counters` | `(name)` | `TEXT PRIMARY KEY` | Counter lookup by table name |

---

## 4. Schema Version History & Migrations

The database file is named `recall-pods.db`. `SQLiteOpenHelper` is initialized with version **4**.

### Version 1 → 2 (`oldVersion < 2`)

| Action | SQL | Purpose |
| :--- | :--- | :--- |
| Add column | `ALTER TABLE episodes ADD COLUMN downloaded_at INTEGER` | Track when an episode was downloaded ([`POD-REQ-02`](../01-product/product-spec.okf.md#req-02)) |
| Add column | `ALTER TABLE episodes ADD COLUMN auto_download_blocked INTEGER NOT NULL DEFAULT 0` | Prevent re-download of purged episodes |
| Backfill | `UPDATE episodes SET downloaded_at=? WHERE file_path IS NOT NULL` | Give existing downloads a full grace period after upgrade |

### Version 2 → 3 (`oldVersion < 3`)

| Action | SQL | Purpose |
| :--- | :--- | :--- |
| Add column | `ALTER TABLE episodes ADD COLUMN text_source TEXT NOT NULL DEFAULT 'NONE'` | Record origin of searchable text ([`POD-REQ-05`](../01-product/product-spec.okf.md#req-05)) |
| Add column | `ALTER TABLE episodes ADD COLUMN transcription_status TEXT NOT NULL DEFAULT 'NONE'` | Track on-device transcription state |
| Backfill | `UPDATE episodes SET text_source = CASE WHEN has_transcript=1 AND transcript_url IS NOT NULL THEN 'FEED_TRANSCRIPT' WHEN has_transcript=1 THEN 'SHOW_NOTES' ELSE 'NONE' END` | Classify existing text sources |

### Version 3 → 4 (`oldVersion < 4`)

| Action | SQL | Purpose |
| :--- | :--- | :--- |
| Create table | `CREATE TABLE IF NOT EXISTS id_counters(name TEXT PRIMARY KEY, last_id INTEGER NOT NULL)` | Guarantee ids are never reused ([`POD-ADR-004`](../evidence-map.okf.md#decisions)) |
| Seed counter | `INSERT OR REPLACE INTO id_counters(name, last_id) SELECT 'shows', IFNULL(MAX(id), 0) FROM shows` | Initialize show counter from existing rows |
| Seed counter | `INSERT OR REPLACE INTO id_counters(name, last_id) SELECT 'episodes', MAX(IFNULL(MAX(id), 0), ?) FROM episodes` | Initialize episode counter from existing rows and leftover audio files on disk |

---

## 5. Data Integrity & Transaction Invariants

* <a id="inv-data-01"></a>**`POD-INV-DATA-01` (Foreign Key Enforcement):** `onConfigure` calls `db.setForeignKeyConstraintsEnabled(true)`. The `episodes.show_id` and `chunks.episode_id` columns declare `ON DELETE CASCADE`, so deleting a show removes its episodes, and deleting an episode removes its chunks.
* <a id="inv-data-02"></a>**`POD-INV-DATA-02` (Id Never Reused):** Every insert into `shows` or `episodes` goes through `insertWithNewId`, which reads the current counter from `id_counters`, computes `maxOf(lastIssued, maxPresent, 0) + 1`, writes the row with `CONFLICT_IGNORE`, and updates the counter. A reused id would hand one show's playback state, summary, or file path to another ([`POD-ADR-004`](../evidence-map.okf.md#decisions)).
* <a id="inv-data-03"></a>**`POD-INV-DATA-03` (Summary Guard):** `saveSummary` writes only when `(id, show_id, guid)` all match, so a summary that finishes after an unsubscribe cannot land on a row SQLite has since reused.
* <a id="inv-data-04"></a>**`POD-INV-DATA-04` (Unsubscribe Atomicity):** `unsubscribe` checks that no episode of the show is loaded in the player, deletes every audio file, and only then deletes the show row. If any file cannot be removed, the show stays and the user is told how many files were removed.
* <a id="inv-data-05"></a>**`POD-INV-DATA-05` (Chunk Replace Atomicity):** `replaceChunks` deletes all existing chunks for an episode and inserts new ones inside a single transaction, then updates `has_transcript` and `text_source` on the episode row.

---

## 6. Gaps

* **No tenant isolation:** This is a single-user Android app. There is no `tenant_id` column. The template's multi-tenant rules do not apply.
* **No WAL mode configured:** The code does not call `enableWriteAheadLogging()`. Not recorded whether this is intentional.
* **No automated instrumentation or Compose UI tests:** The evidence map confirms none exist.
* **Speech-to-text, semantic search, GGUF models, OPML:** Planned in PLAN.md phases 2–5 and not built. No schema changes for these exist yet.
