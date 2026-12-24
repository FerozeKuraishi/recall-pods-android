---
type: data-schema
title: "Recall Pods — Data Schema"
description: "SQLite schema version 4: tables, indexes, migrations and rules."
resource: "../app/src/main/java/app/recall/pods/data/Store.kt"
tags:
  - data-schema
  - sqlite
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "active"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "./product-spec.okf.md"
    description: "Requirements"
  - resource: "./solution-design.okf.md"
    description: "Architecture"
---

# Recall Pods — Data Schema

One SQLite file, `recall-pods.db`, version 4, in private app storage. [`Store.kt`](../app/src/main/java/app/recall/pods/data/Store.kt)
owns it, and nothing else runs SQL. Android backup is off. Settings are in SharedPreferences, not here.

## <a id="er-diagram"></a>1. Entities

```mermaid
erDiagram
    SHOWS ||--o{ EPISODES : "has"
    EPISODES ||--o{ CHUNKS : "is searched through"

    SHOWS {
        integer id PK
        text title
        text author
        text feed_url
        text art_url
        integer keep_latest
        integer auto_delete
        integer added_at
    }

    EPISODES {
        integer id PK
        integer show_id FK
        text guid
        text title
        integer pub_ts
        text audio_url
        integer duration_s
        text description
        text art_url
        text file_path
        integer played
        integer played_at
        integer kept
        integer position_ms
        text transcript_url
        integer has_transcript
        text summary
        integer downloaded_at
        integer auto_download_blocked
        text text_source
        text transcription_status
    }

    CHUNKS {
        integer id PK
        integer episode_id FK
        real start_s
        text text
    }

    ID_COUNTERS {
        text name PK
        integer last_id
    }
```

`ID_COUNTERS` has no foreign key. It has one row for each table whose ids must never repeat.

## 2. Tables

### <a id="tbl-01"></a>`POD-TBL-01`: `shows` (`SHOWS`)

| Column | Type | Notes |
| :--- | :--- | :--- |
| `id` | `INTEGER` | Primary key. Never reused |
| `title` | `TEXT` | — |
| `author` | `TEXT` | Default empty |
| `feed_url` | `TEXT` | Unique |
| `art_url` | `TEXT` | Nullable |
| `keep_latest` | `INTEGER` | Newest N to download, default 3. `-1` means all, `0` means none |
| `auto_delete` | `INTEGER` | 0 leaves the show out of cleanup, default 1 |
| `added_at` | `INTEGER` | Milliseconds |

### <a id="tbl-02"></a>`POD-TBL-02`: `episodes` (`EPISODES`)

| Column | Type | Notes |
| :--- | :--- | :--- |
| `id` | `INTEGER` | Primary key. Never reused |
| `show_id` | `INTEGER` | References `shows(id)`, deleted with it |
| `guid` | `TEXT` | Unique within a show |
| `title` | `TEXT` | — |
| `pub_ts` | `INTEGER` | Publish time |
| `audio_url` | `TEXT` | Follows the feed when the host moves it |
| `duration_s` | `INTEGER` | From the feed, default 0. Can be shorter than the audio |
| `description` | `TEXT` | Show notes, default empty |
| `art_url` | `TEXT` | Nullable |
| `file_path` | `TEXT` | Null when the audio isn't on the phone |
| `played` | `INTEGER` | 0 or 1, default 0 |
| `played_at` | `INTEGER` | Milliseconds, nullable |
| `kept` | `INTEGER` | 1 protects it from automatic cleanup, default 0 |
| `position_ms` | `INTEGER` | Resume point, default 0 |
| `transcript_url` | `TEXT` | Nullable |
| `has_transcript` | `INTEGER` | 1 when any text is indexed, **including show notes** |
| `summary` | `TEXT` | Nullable |
| `downloaded_at` | `INTEGER` | Milliseconds, nullable. Added in v2 |
| `auto_download_blocked` | `INTEGER` | 1 after a removal, so it isn't fetched again. Added in v2 |
| `text_source` | `TEXT` | `NONE`, `SHOW_NOTES`, `FEED_TRANSCRIPT` or `LOCAL_STT` (unused). Added in v3 |
| `transcription_status` | `TEXT` | Reserved for speech-to-text, which isn't built. Added in v3 |

Unique: `(show_id, guid)`. Index: `idx_ep_show_pub (show_id, pub_ts DESC)`.

### <a id="tbl-03"></a>`POD-TBL-03`: `chunks` (`CHUNKS`)

| Column | Type | Notes |
| :--- | :--- | :--- |
| `id` | `INTEGER` | Primary key |
| `episode_id` | `INTEGER` | References `episodes(id)`, deleted with it |
| `start_s` | `REAL` | Start in seconds. 0 for show notes |
| `text` | `TEXT` | About 1,200 characters |

Index: `idx_chunks_ep (episode_id)`. Search pages through `(episode_id, id)`, 2,000 rows at a time.

### <a id="tbl-04"></a>`POD-TBL-04`: `id_counters` (`ID_COUNTERS`)

| Column | Type | Notes |
| :--- | :--- | :--- |
| `name` | `TEXT` | Primary key: `shows` or `episodes` |
| `last_id` | `INTEGER` | Highest id ever given out |

## 3. Rules

- <a id="inv-data-01"></a>**`POD-INV-DATA-01`** A new id is higher than both the counter and the table's highest id ([`POD-ADR-004`](./decisions/adr-004-ids-never-reused.okf.md)).
- <a id="inv-data-02"></a>**`POD-INV-DATA-02`** `file_path` is cleared only after the file is gone, and only for a file at the app's own path for that episode.
- <a id="inv-data-03"></a>**`POD-INV-DATA-03`** A summary is saved only if the id, show and GUID still match the episode it was written for.
- <a id="inv-data-04"></a>**`POD-INV-DATA-04`** Replacing an episode's chunks and its text source happens in one transaction.

## 4. Migrations

| To | Change | Existing data |
| :--- | :--- | :--- |
| 2 | Adds `downloaded_at`, `auto_download_blocked` | Existing downloads count as downloaded at the upgrade, so they get a full waiting period |
| 3 | Adds `text_source`, `transcription_status` | Source worked out from `has_transcript` and `transcript_url` |
| 4 | Adds `id_counters` | Starts at the highest id in the tables, or in leftover audio file names |

The id rule has unit tests. The migrations have no automated test. The v3 to v4 upgrade was checked on an emulator (#3).
