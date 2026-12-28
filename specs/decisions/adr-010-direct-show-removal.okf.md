---
type: decision
title: "POD-ADR-010: Direct show removal from the Shows grid and show page"
description: "Expose show removal directly in the Shows grid menu and as a visible button on the show page, sharing one playback-guard and confirmation flow."
resource: "../../app/src/main/java/app/recall/pods/"
tags:
  - decision
  - adr
  - ux
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "accepted"
  decision_id: "POD-ADR-010"
  date: "2026-12-27"
generated:
  by: "agent/antigravity"
  at: "2026-12-28T03:55:00Z"
sources:
  - resource: "../product-spec.okf.md"
    description: "Requirements POD-REQ-12"
  - resource: "../build-plan.okf.md"
    description: "Work unit POD-WU-25"
---

# <a id="adr-010"></a>`POD-ADR-010`: Direct show removal from the Shows grid and show page

* **Status:** `accepted`
* **Decided:** 2026-12-27 (`POD-WU-25`)
* **Record:** Written before the code on 2026-12-27

## Context
Closed testing showed that listeners struggled to find how to remove a show they added by mistake: the action lived only inside `ShowDetail` as a quiet red text link (`Unsubscribe and delete downloads`). Listeners expected either a menu on the `Shows` grid card or a clearly visible button on the show page.

## Options
1. **Chosen:** Add a `⋮` menu on each `Shows` grid card (`Choose download rule`, `Pick episodes`, `Remove show`) and replace the quiet text link on `ShowDetail` with a clear `Remove show` button with a delete icon. Keep menu action ordering and playback-guard checks in a pure `policy/ShowRemoval.kt` helper.
2. Leave removal only on `ShowDetail` and make the text link larger. Doesn't help listeners who look for removal on the grid.
3. Add a swipe-to-delete gesture on the grid. Easy to trigger by accident and hard to discover.

## Decision
Both the `Shows` grid `⋮` menu and `ShowDetail` share one `ShowUnsubscribeDialog` confirmation composable and the same playback-loaded guard. `AppViewModel.loadedShowId` resolves the loaded episode's `showId` off the main thread via `syncLoadedEpisode(episodeId)`. All stale citations in `Ask` continue to be cleared on removal (`POD-AC-05.3`).

## Consequences
* `+` Removing a show takes 2 taps from `Shows` or 1 tap from `ShowDetail` without hunting for a text link
* `+` The confirmation dialog and playback-stop guard stay consistent across both entry points
* `+` Pure rule logic in `policy/ShowRemoval.kt` is unit-tested on JVM without Android dependencies
* `-` Slightly more UI surface area on each `Shows` card (a compact `MoreVert` icon button)

## <a id="const-adr-010-01"></a>Rules for changes
- **MUST:** Require confirmation before deleting a show and block removal while an episode of that show is loaded in the player.
- **MUST:** Clear `loadedShowId` lookup off the main thread (never query SQLite during composition).
- **Checked by:** `ShowRemovalTest` and `ArchitectureTest`
