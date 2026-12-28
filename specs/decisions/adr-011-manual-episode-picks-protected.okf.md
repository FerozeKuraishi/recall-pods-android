---
type: decision
title: "POD-ADR-011: Separate manual episode picker with auto-protected downloads"
description: "Keep manual episode picking separate from the automatic keepLatest rule, and automatically protect manually picked downloads from automatic cleanup."
resource: "../../app/src/main/java/app/recall/pods/"
tags:
  - decision
  - adr
  - storage
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "accepted"
  decision_id: "POD-ADR-011"
  date: "2026-12-27"
generated:
  by: "agent/antigravity"
  at: "2026-12-28T03:55:00Z"
sources:
  - resource: "../product-spec.okf.md"
    description: "Requirements POD-REQ-13"
  - resource: "../build-plan.okf.md"
    description: "Work unit POD-WU-26"
---

# <a id="adr-011"></a>`POD-ADR-011`: Separate manual episode picker with auto-protected downloads

* **Status:** `accepted`
* **Decided:** 2026-12-27 (`POD-WU-26`)
* **Record:** Written before the code on 2026-12-27

## Context
Previously, after adding a show, the only way to download more episodes was either changing the show's automatic rule (`Latest N` or `All episodes`) or tapping each episode individually. Listeners who wanted 3–5 more episodes or a few specific older episodes had no good workflow, and older episodes downloaded outside `keepLatest` would immediately be deleted by automatic `deleteOutsideLatest` cleanup on the next refresh.

## Options
1. **Chosen:** Add a separate `Pick episodes` dialog (reachable from both `ShowDetail` and the `Shows` card `⋮` menu) that lists known episodes, filters by title, offers `+3 more` / `+5 more` / `Clear` shortcuts, downloads selected episodes through `Sync.downloadEpisodes` + `DownloadGate`, indexes their text, and marks each downloaded pick protected (`kept = true`).
2. Fold manual picks into `EpisodeSelectionDialog` by increasing `keepLatest`. Changes the listener's ongoing automatic rule and still can't grab a specific older episode without downloading everything newer than it.
3. Download picked episodes without protecting them. Confusing: the next refresh immediately deletes the episode the listener just asked to download.

## Decision
Keep `EpisodeSelectionDialog` strictly for the ongoing automatic rule (`keepLatest` / `All episodes`), and put manual selection in `SpecificEpisodesDialog` backed by pure rules in `policy/EpisodePicker.kt`. `Sync.downloadEpisodes` holds `Sync.lock`, enforces `DownloadGate` throughout every transfer (`POD-ADR-005`), skips already-downloaded episodes, allows explicitly picked played or previously-removed episodes, sets `kept = true` on each finished pick, and indexes episode text for summaries and Ask.

## Consequences
* `+` Listeners can grab specific back-catalog episodes or `+3/+5 more` without changing their ongoing `Latest N` rule
* `+` Auto-protecting finished picks prevents `deleteOutsideLatest` cleanup from deleting what the listener just chose
* `+` Listeners can still unprotect (`Stop protecting`) or manually remove any picked episode later
* `-` Manually picked episodes stay on the phone until unprotected or removed, which the dialog states plainly

## <a id="const-adr-011-01"></a>Rules for changes
- **MUST:** Run manual batch downloads under `Sync.lock` and check `DownloadGate` before and during every transfer.
- **MUST:** Protect (`kept = true`) a manually picked episode only after its file download succeeds.
- **MUST:** Keep `policy/EpisodePicker.kt` free of Android and non-`policy` package imports.
- **Checked by:** `EpisodePickerTest`, `RetentionTest` and `ArchitectureTest`
