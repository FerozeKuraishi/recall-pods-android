---
type: decision
title: "Recall Pods for iOS — IOS-ADR-003 · Local library"
description: "Keep platform storage independent and preserve an exit through open, tested data."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
  decision_id: "IOS-ADR-003"
  date: "2026-12-26"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../../data-schema.okf.md"
    description: "Android schema"
  - resource: "../../decisions/adr-004-ids-never-reused.okf.md"
    description: "Stable identities"
---

# IOS-ADR-003 · Local SQLite with a portable snapshot

**Proposed.** Use SQLite behind a small Swift repository. Keep Android's `Store` unchanged apart from narrowly tested rule integration.
Sharing a live database format ties upgrades to both apps and couples file paths to two sandboxes.
SwiftData, a shared ORM or a hosted database would require migration or runtime commitments before any benefit is measured.

- Adopt [identity and transaction semantics](../data-schema.okf.md) in independent schemas. Permit a different database adapter if the migration, deletion, pagination and export tests pass unchanged.
- Store the library and durable offline media in private Application Support. Use relative keys and a separate purgeable cache for artwork. Disable app-managed cloud sync. Apply and recheck [backup exclusion](https://developer.apple.com/documentation/foundation/urlresourcekey/isexcludedfrombackupkey) on private directories and replacement files, including SQLite sidecars. Test the resulting backup behavior before making a privacy claim.
- Test file protection after first unlock and during locked playback. Keep private text and secrets inaccessible to background work that does not need them. Defer protected writes until available. Confirm playback can reopen the media it needs without relaxing protection across the library.
- A listener who deletes the app may lose local data. Provide [reviewed export](../data-schema.okf.md#export) and explain that it contains private library history. A readable export and an offline round trip are the exit test. Require neither Apple services nor a Recall account to decode it.

**Cost.** Two storage adapters can drift. Run identical fixture transitions against both, including a high-water ID after deletion, a moved enclosure, a stale citation and a failed unlink. Revisit a shared query layer only if measured drift warrants it.
