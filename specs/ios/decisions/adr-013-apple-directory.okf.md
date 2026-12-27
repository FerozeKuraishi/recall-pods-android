---
type: decision
title: "Recall Pods for iOS — IOS-ADR-013 · Find podcasts in Apple's directory"
description: "Words go to Apple only when the listener taps Search. Feed links are never sent, and following by link works without the directory."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
  decision_id: "IOS-ADR-013"
  date: "2026-12-27"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-27T23:00:00Z"
sources:
  - resource: "../product-spec.okf.md"
    description: "IOS-REQ-01"
  - resource: "../interface-contract.okf.md"
    description: "Outbound allowlist"
---

# IOS-ADR-013 · Find podcasts in Apple's directory

**Proposed** on 27 December 2026 for ticket 08E of [IOS-WU-08](../build-plan.okf.md#wu-08). The owner asked for Apple's directory.

## Decision

1. **Apple's public podcast search, as on Android.** At most 8 shows per search, no account and no key.
2. **Words are sent only when the listener taps Search,** never while typing. The screen says that Apple receives them. They aren't saved or logged.
3. **The name has its own field.** Android has one field for names and links. Here a feed link pasted as a name is refused before anything is sent, because private feeds carry their key in the address.
4. **An Apple Podcasts link looks up its show number.** Only the number is sent.
5. **Requests stay with Apple.** HTTPS, no cookies, at most 1 MiB, and a redirect to another host is refused.
6. **Results without an open feed, or with an address that can't be HTTPS, are left out.** The same feed is listed once.
7. **The directory is replaceable.** Without one, the name field disappears and following by link still works.

## Consequences

- No match and a failed search have different messages.
- Finding works on any connection, including mobile data. Downloads after following still obey the Wi-Fi rule.
- Artwork isn't shown, so no other server is contacted before the listener follows a show.
- Apple can change or limit this service. Tests never call it.
