---
type: data-schema
title: "Recall Pods for iOS — Library and exchange format"
description: "iOS SQLite v1, mutation recovery and a portable library snapshot."
resource: "./index.md"
tags:
  - ios
  - data-schema
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../data-schema.okf.md"
    description: "Android v4"
  - resource: "../decisions/adr-004-ids-never-reused.okf.md"
    description: "ID allocation"
  - resource: "./decisions/adr-003-local-library.okf.md"
    description: "Storage decision"
---

# Local library and export v1

**Proposed iOS schema version 1.** No Android database migration, shared database file, sync or cloud account.
Use [Android's column definitions](../data-schema.okf.md#2-tables) as the reference for like-named columns.
SQLite integers hold signed 64-bit IDs, epoch milliseconds and positions in milliseconds. Flags are 0 or 1.
Duration from RSS is in seconds. Timestamps for transcript cues are fractional seconds. Store times in UTC.

**What exists now.** Version 1 creates `shows`, `episodes` and `id_counters` ([ADR-008](./decisions/adr-008-library-package.okf.md)). Version 2 adds `transfers` and `settings` ([ADR-009](./decisions/adr-009-foreground-downloads.okf.md)). Version 3 adds `chunks`, whose IDs are never reused ([ADR-012](./decisions/adr-012-search-on-the-phone.okf.md)). Version 4 adds `episodes.summary_model` ([ADR-016](./decisions/adr-016-reviewed-reports.okf.md)).
The store refuses to unfollow while any episode has audio. The app removes those files first, and keeps the show if one can't be deleted.
Removing a download by hand sets `auto_download_blocked` first, then deletes the file, then clears `audio_key`. A crash in between leaves a missing file, which the next launch notices, and never fetches it again.

## Tables and differences

| Entity | Proposed columns and constraints |
| --- | --- |
| `shows` | `id` PK, unique `feed_url`, `title`, `author`, nullable `art_url`, `keep_latest` default 3 (−1 all, 0 none), `auto_delete` default 1, `added_at` |
| `episodes` | `id` PK, `show_id` FK, `guid`, `title`, `pub_ts`, `audio_url`, `duration_s`, `description`, nullable `art_url` and `transcript_url`. Unique `(show_id,guid)`. Index `(show_id,pub_ts DESC,id DESC)` |
| Episode state on the same row | `played`, nullable `played_at`, `position_ms`, `kept`, nullable `audio_key` and `downloaded_at`, `auto_download_blocked`, `text_source`, `text_revision`, nullable `summary` and `summary_model`. Derive indexed text from chunks. No transcription job |
| `chunks` | `id` PK, `episode_id` FK, `start_s`, `text`. Index `(episode_id,id)` for seek paging. Source is NONE, SHOW_NOTES or FEED_TRANSCRIPT on the episode |
| `id_counters` | `name` PK for shows and episodes, `last_id`. In the insert transaction allocate `max(last_id, tableMax, 0) + 1` and advance the counter. Never reset on deletion. Abort on overflow |
| `transfers` | `kind` and `owner_id` composite key, `generation`, `phase`, `bytes`, nullable `validator`, `attempts` and `wait_code`. At most one active generation per key. Resolve the address from current records. Discard invalidated work |
| `settings` | Versioned local preferences for cleanup, network, selected backend and configuration revision. Keep credentials in device-only Keychain. No server secret in a preference or job |

Enable foreign keys on every connection, cascading shows → episodes → chunks. Delete associated transfer records explicitly.
Use prepared statements. Update chunks, source and revision in one transaction. Replace text only when the source content changes.
The chosen server is three `settings` rows: `ai_address`, `ai_model` and `ai_needs_key`. Without them AI is off.
A summary is written to `episodes.summary` once, together with its model in `summary_model`, and only while the ID, show, GUID and `text_revision` it was made from still match.
Keep Ask answers transient. Resolve citations by show, episode, GUID and revision before use. Save summaries conditionally on the same identity.
Serialize schema upgrades, test from each shipped version with interrupted migration and preserve the old database on failure.
Refuse a newer unsupported schema without resetting it.

## <a id="mutations"></a>Mutations and recovery

1. The library writer reserves a transfer generation for an existing owner, then releases control for network IO.
   A unique private staging file belongs to that generation. Cancel on removal, unfollow or enclosure replacement.
2. When bytes finish, recheck owner, identity, generation and size. The network policy no longer matters, because no more bytes are needed. Mark promotion pending, rename on the same volume,
   then set the relative key, download time and clear the block in a transaction. A stale completion can discard only its own partial.
3. For cleanup, match the approved snapshot including ID, file key, generation, byte length and modification time.
   Resolve inside the owned directory, refuse links and escapes, and recheck protection, settings and eligibility with the writer held.
   Journal the deletion, unlink, then clear key and time and set the automatic download block. On failure keep the reference and report a safe count.
4. On restart reconcile pending operations against actual files before scheduling. Finish a recorded promotion only with a valid owner and complete file.
   Finish a recorded deletion only if the file is gone. Otherwise reassess eligibility. Mark unexplained missing media unavailable.
   Never infer a successful download from a partial. Refuse deletion if a protected store cannot be read while locked.
5. Unfollow first checks the loaded item. On partial deletion failure keep the show and remaining references, allow retry and show a count.
   On success delete dependent records and invalidate in-flight jobs and visible answers.

## <a id="export"></a>Portable snapshot

A user-requested UTF-8 JSON document is the portable contract. The sample is synthetic.
Use exact feed address as show identity, scoped GUID as episode identity and decimal strings for milliseconds to avoid number conversion loss.

```json
{
  "format": "recall-pods-library",
  "version": 1,
  "settings": {
    "wifiOnly": true, "cleanupEnabled": false, "playedAfterDays": 1,
    "deletePlayed": true, "deleteOutsideLatest": true,
    "downloadedBeforeDays": null, "deleteUnfinished": false
  },
  "shows": [{
    "feed": "https://example.invalid/feed", "title": "Fixture",
    "keepLatest": 3, "autoDelete": true,
    "episodes": [{
      "guid": "fixture-1", "title": "Sample", "positionMs": "12000",
      "played": false, "playedAtMs": null, "kept": true,
      "autoDownloadBlocked": false, "summary": null, "summaryModel": null
    }]
  }]
}
```

- `summaryModel` is optional. The listener picks the shows and sees flagged addresses first ([ADR-017](./decisions/adr-017-reviewed-export.okf.md)).
- Include all tracked episodes, even ones no longer published. Sort by feed then GUID for comparisons. `null` age disables that cleanup rule.
  A missing feed GUID uses the Android fallback enclosure address. Warn that private feed URLs, fallback IDs and summaries can contain sensitive information.
- Exclude keys, server settings, credentials stores, consent, local IDs, job state, paths, media, model files, transcripts, queries, answers and logs.
  Never export URLs with embedded user credentials. Explain any excluded subscription and allow cancel. Require review of token-bearing links.
- Write only after explicit approval to a user-selected destination. Remove app staging copies on cancel or completion. There is no automatic transfer.
- Check with a separate, offline reader in tests. Reject unknown major versions, duplicate identities, invalid limits, overflows and malformed values.
  Ignore additive optional fields. Allocate fresh local IDs in an empty scratch store, preserve state, disable network and compare a normalized re-export.
  A production importer, Android export UI and two-way merge are separate future work. Restore library state from the snapshot and fetch media separately.
