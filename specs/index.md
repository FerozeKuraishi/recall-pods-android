---
okf_version: "0.2"
---

# Recall Pods — Specifications

Start with the solution design for the diagrams, or the evidence map to check a claim against code and commits.

## iOS planning
- [iPhone specifications](./ios/index.md) — proposed shared rules, native integrations and a portability test
- [Build plan](./ios/build-plan.okf.md) and [frontier model workflow](./ios/aidlc-workflow.okf.md) — work units, Qwen 4 briefs and release gates

## Lifecycle
- [Workflow and state](./aidlc-workflow.okf.md) — how work moves from spec to release, and where it stands
- [Evidence map](./evidence-map.okf.md) — requirement to code, test, commit and pull request; authorship; known gaps

## Product
- [Product spec](./product-spec.okf.md) — problem, listeners, requirements and acceptance criteria

## Architecture
- [Solution design](./solution-design.okf.md) — C1 to C3, key flows and quality targets
- [Interface contract](./interface-contract.okf.md) — the AI backend interface and every outbound request
- [Data schema](./data-schema.okf.md) — SQLite schema version 4
- [Technical debt](./tech-debt.okf.md)
- [Component board](./diagrams/c3-components.excalidraw.md) — Excalidraw version of the C3 diagram

## Decisions
- [ADR-001](./decisions/adr-001-swappable-llm-backends.okf.md) — One AI interface, three runtimes
- [ADR-002](./decisions/adr-002-crash-guard.okf.md) — Detect native crashes with a saved marker
- [ADR-003](./decisions/adr-003-bm25-search.okf.md) — Keyword search without embeddings
- [ADR-004](./decisions/adr-004-ids-never-reused.okf.md) — Never reuse show or episode ids
- [ADR-005](./decisions/adr-005-download-gate.okf.md) — One network decision, rechecked during transfers
- [ADR-006](./decisions/adr-006-verified-models.okf.md) — Pinned and checked model files
- [ADR-007](./decisions/adr-007-pinned-ai-jobs.okf.md) — Each AI job stays on one backend
- [ADR-008](./decisions/adr-008-event-code-logs.okf.md) — Logs hold event codes, never free text
- [ADR-009](./decisions/adr-009-one-way-packages.okf.md) — Packages depend in one direction
- [ADR-010](./decisions/adr-010-direct-show-removal.okf.md) — Direct show removal from the Shows grid and show page
- [ADR-011](./decisions/adr-011-manual-episode-picks-protected.okf.md) — Separate manual episode picker with auto-protected downloads

## Build, test and release
- [Module context](./module-context.okf.md) — read first when changing code
- [Build plan](./build-plan.okf.md) — work units, gates and handoffs
- [TDD build plan](./tdd-plan.okf.md) — the test behind each feature, red checks, and test-first plans
- [Test spec](./test-spec.okf.md) — coverage by requirement, manual checks and gaps
- [Live operations](./live-ops.okf.md) — release steps and runbooks

## Original documents
- [Architecture plan](./history/PLAN.md), [UX plan](./history/UX_PLAN.md) and [release plan](./history/RELEASE_PLAN.md)
- [Ticket briefs for the local model](./briefs/README.md)
