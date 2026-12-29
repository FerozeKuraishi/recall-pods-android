---
type: module-context
title: "Recall Pods — Module Context"
description: "The short card to read before changing code: package map, rules and commands."
resource: "../app/src/main/java/app/recall/pods/"
tags:
  - module-context
  - agents
aidlc:
  module_code: "POD"
  phase: "build"
  status: "active"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "./product-spec.okf.md"
    description: "Requirements"
  - resource: "./solution-design.okf.md"
    description: "Architecture"
  - resource: "./tech-debt.okf.md"
    description: "Known debt"
---

# Recall Pods — Module Context

**What it is:** a private Android podcast player with optional AI summaries and cited answers.
Kotlin, Compose, minSdk 31, targetSdk 36, one Gradle module, no backend.

**What it isn't:** a cloud service, a transcriber or a sync client.

## 1. Where to look

| To change | Start in | Test |
| :--- | :--- | :--- |
| What downloads or gets deleted | `policy/Retention.kt`, `data/MemorySaver.kt` | `RetentionTest` |
| Removing a show easily | `policy/ShowRemoval.kt`, `ui/Screens.kt` | `ShowRemovalTest` |
| Picking specific or more episodes | `policy/EpisodePicker.kt`, `data/Sync.kt`, `ui/SpecificEpisodesDialog.kt` | `EpisodePickerTest` |
| Playback control spacing & layout | `ui/PlayerControlsLayout.kt`, `ui/Screens.kt` | `PlayerControlsLayoutTest` |
| When downloads may run | `policy/DownloadPolicy.kt`, `policy/DownloadGate.kt` | `DownloadAndLogsTest`, `DownloadGateTest` |
| Feed refresh | `data/Sync.kt`, `feed/FeedParser.kt` | `FeedParserTest` |
| Answers and summaries | `ai/Features.kt`, `ai/PromptBudget.kt` | `PromptBudgetTest`, `TranscriptsTest` |
| A model or runtime | `ai/ModelCatalog.kt`, an `LlmBackend` | `GraniteCatalogTest`, `AiUtilsTest` |
| Model server rules | `ai/ServerPolicy.kt` | `ServerPolicyTest` |
| Model buttons and states | `ui/ModelActions.kt` | `ModelActionsTest` |
| Logs and error messages | `diag/AppLogs.kt`, `diag/ErrorText.kt` | `ErrorEventsTest`, `LogReviewTest` |

## 2. Rules

1. **Logs:** use `AppLogs.record(component, event_code, error, status)`. Never pass text a person wrote or a server returned ([`POD-ADR-008`](./decisions/adr-008-event-code-logs.okf.md)).
2. **AI jobs:** get one `AiRuntime.session()` per job. Don't fetch the backend again midway ([`POD-ADR-007`](./decisions/adr-007-pinned-ai-jobs.okf.md)).
3. **Offline downloads:** go through a `DownloadGate`. Waiting isn't a failure ([`POD-ADR-005`](./decisions/adr-005-download-gate.okf.md)).
4. **Files and the library:** change them through `Sync`, which holds the lock.
5. **New rows:** use `Store.insertWithNewId` for shows and episodes ([`POD-ADR-004`](./decisions/adr-004-ids-never-reused.okf.md)).
6. **Prompts:** size them with `PromptBudget`. The smallest model has 1,280 tokens for prompt and reply.
7. **Built-in models:** change the revision, size and checksum together ([`POD-ADR-006`](./decisions/adr-006-verified-models.okf.md)).
8. **Threads:** no database or file reads on the main thread.
9. **Imports:** a package uses only the packages below it. `ArchitectureTest` lists them ([`POD-ADR-009`](./decisions/adr-009-one-way-packages.okf.md)).

## 3. Commands

```sh
./gradlew :app:testDebugUnitTest --tests "*RetentionTest"
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
node scripts/ux-fixture.cjs                  # made-up feed and model server
node scripts/validate_okf.mjs --root specs
```
