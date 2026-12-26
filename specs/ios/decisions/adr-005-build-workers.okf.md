---
type: decision
title: "Recall Pods for iOS — IOS-ADR-005 · Replaceable build workers"
description: "Use Qwen 4 for bounded drafting and retain independent review and replay."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
  decision_id: "IOS-ADR-005"
  date: "2026-12-26"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../../../AGENTS.md"
    description: "Local-model rules"
  - resource: "../../../scripts/qwen/run_ticket.py"
    description: "Current implementation"
  - resource: "../../briefs/A1/brief-test.md"
    description: "Red brief example"
---

# IOS-ADR-005 · Frontier review and replaceable workers

**Proposed.** Keep the work unit, test oracle, diff and checks in ordinary repository formats.
Make Qwen 4 via local Ollama the planned drafting worker. Keep model selection out of both app binaries and CI requirements.

Letting one unrestricted coding model own acceptance, implementation and release would hide errors that pass its own tests.
A fixed hosted orchestration service would make builds depend on that service. Instead, follow the
[brief and replay protocol](../aidlc-workflow.okf.md#runner). The frontier model owns the criteria, independent review,
project integration and documented stop conditions. The owner approves release actions.

**Trade-off.** More small commits and local checks. In return, a different reviewer can reproduce an accepted change from source
without any prompts, model weights or live model server. Verify with a clean build on a machine without Ollama.
A different worker must pass the same sample tickets and controls before substitution. Record the profile, model digest,
revision, repairs, omissions and final author for each task. Do not commit raw exchanges.
