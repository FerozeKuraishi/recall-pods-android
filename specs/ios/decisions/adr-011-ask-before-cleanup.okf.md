---
type: decision
title: "Recall Pods for iOS — IOS-ADR-011 · Ask before cleaning up"
description: "Automatic cleanup starts off. A manual cleanup removes only the files that were shown, approved and are still the same."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
  decision_id: "IOS-ADR-011"
  date: "2026-12-27"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-27T19:00:00Z"
sources:
  - resource: "../product-spec.okf.md"
    description: "IOS-REQ-02"
  - resource: "../data-schema.okf.md"
    description: "Mutations and recovery"
---

# IOS-ADR-011 · Ask before cleaning up

**Proposed** on 27 December 2026 for ticket 07E of [IOS-WU-07](../build-plan.okf.md#wu-07).

## Decision

1. **Automatic cleanup starts off.** Android starts with it on. Here the listener was told that the app asks first. Turning it on asks once and explains that later removals don't ask.
2. **The rules are Android's:** played for 1, 7 or 30 days, outside the newest episodes of a show, and optionally downloaded 7, 30 or 90 days ago. The defaults are 1 day, on and off. A show can be left out, and an episode can be protected.
3. **Approval covers a snapshot.** Each candidate carries its file name, size and modification time. Removing works out the candidates again and deletes only approved ones that are still identical. Anything else is skipped and counted.
4. **Automatic cleanup runs only when the app comes to the front.** Changing a rule or a show's episode count never deletes at once, so a mistake can be undone.
5. **Removal goes through the same step as removing by hand.** It refuses the loaded episode, blocks automatic fetching and keeps the reference when a file can't be deleted.

## Consequences

- Phones fill up sooner than on Android until the listener reviews or turns cleanup on.
- An older episode that was downloaded by hand is outside the newest ones, so it is a candidate. The screen says so. Protecting it keeps it.
- Unfinished downloads aren't offered yet. Leftovers without a download are already removed at launch.
