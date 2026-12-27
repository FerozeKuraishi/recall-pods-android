---
type: decision
title: "Recall Pods for iOS — IOS-ADR-004 · Optional AI"
description: "Keep inference optional and bind data to one approved destination."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
  decision_id: "IOS-ADR-004"
  date: "2026-12-26"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../../decisions/adr-001-swappable-llm-backends.okf.md"
    description: "Backend contract"
  - resource: "../../decisions/adr-007-pinned-ai-jobs.okf.md"
    description: "Session pinning"
  - resource: "../../decisions/adr-006-verified-models.okf.md"
    description: "Verified artifacts"
---

# IOS-ADR-004 · Optional AI with explicit consent

**Proposed.** Deliver local keyword retrieval before generation. Use a fake backend first, then a listener-selected HTTPS endpoint
through the [AI contract](../interface-contract.okf.md#outbound). Qwen 4 is a development worker. The iPhone requires no Ollama,
developer API token or particular inference vendor.

1. Explain the destination and fields before sending anything. Reconfirm a changed destination or sharing scope.
   Disable and revoke future access on request. End every job on configuration change, including between summary windows.
2. Normalize scheme, host and effective port. Reject credentials in URLs, malformed endpoints and unsupported schemes before lookup.
   Keep keys in non-synchronizing [device-only Keychain items](https://developer.apple.com/documentation/security/ksecattraccessiblewhenunlockedthisdeviceonly).
   A locked key means wait for unlock. Clear credentials on forget. Never infer consent from a leftover key after reinstall.
3. Keep [App Transport Security](https://developer.apple.com/documentation/security/preventing-insecure-network-connections) intact.
   Android permits some cleartext local servers. The iOS proposal initially requires trusted HTTPS even on a LAN.
   Explain this limitation and handle [local network permission](https://developer.apple.com/documentation/technotes/tn3179-understanding-local-network-privacy) with a purpose string, denied state and no fallback host.
4. Use an ephemeral request delegate that refuses redirects. Apple's [redirect contract](https://developer.apple.com/documentation/foundation/urlsessiontaskdelegate/urlsession%28_%3Atask%3Awillperformhttpredirection%3Anewrequest%3Acompletionhandler%3A%29) rules out background sessions for these requests.
   Never retry a job on another provider. Stop inference on cancellation or loss of execution. Preserve the last committed result.

## Local provider decision

Compare a system provider, a bundled inference engine with separately verified data, and continuing without local generation.
Measure supported devices, language availability, offline operation, startup, peak memory, thermal behavior, context, license and maintenance.
Treat Android LiteRT-LM weights and Gemini Nano integration as unproven on iOS. No catalog row without device evidence.
For native initialization, record a pending marker keyed to version and file before entering the engine.
An uncleared marker disables automatic retry pending a deliberate recovery action. Do not infer a precise iOS crash cause from a marker.

A selectable local backend must pass the same cancellation, context and completion tests with network disabled.
A downloadable one also needs file integrity, interruption, consent and [release review](../live-ops.okf.md#release).
A failed evaluation leaves the player and local search available. No runtime is allowed to become an application prerequisite.
