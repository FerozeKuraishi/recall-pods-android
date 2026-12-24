---
type: solution-design
title: "Recall Pods — Solution Architecture (C1–C3)"
description: "Architectural blueprint defining system context (C1), containers (C2), and components (C3) for the Recall Pods single-module Android app."
resource: "app/src/main/java/app/recall/pods/"
tags:
  - architecture
  - solution-design
  - c4-model
  - phase-2
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "draft"
  architect: "Claude Opus 5.6"
generated:
  by: "agent/qwen4-35b-a3b"
  at: "2026-12-24T18:00:00Z"
sources:
  - resource: "../01-product/product-spec.okf.md"
    description: "Upstream product requirements and business invariants"
---

# Recall Pods — Solution Architecture

## 1. Architectural Overview & Executive Summary

- **Solution Summary:** Recall Pods is a single-module Android app that lets a listener follow podcast shows, keep the latest episodes on-device, play them in the background, and use on-device or server AI to summarize and answer questions about episode content. The architecture separates data persistence, feed parsing, AI inference, playback, policy enforcement, diagnostics, and background work into distinct packages with controlled dependencies.
- **Architectural Pattern:** Layered with a provider-agnostic AI abstraction. The `ai` package defines a `LlmBackend` interface that three runtime implementations satisfy (ML Kit GenAI, LiteRT-LM, local HTTP server). Policy packages (`policy/`) enforce network and retention rules that the data and work layers consult before acting.
- **Key Design Drivers:**
  1. Listener chooses where AI runs — on-device or a local server — without the rest of the app knowing which runtime is active ([`POD-REQ-06`](../01-product/product-spec.okf.md#req-06), [`POD-ADR-001`](./decision-record.okf.md#adr-001)).
  2. Private data (keys, episode text) reaches only the server the listener chose; logs hold event codes, never free text ([`POD-REQ-09`](../01-product/product-spec.okf.md#req-09), [`POD-REQ-10`](../01-product/product-spec.okf.md#req-10), [`POD-ADR-007`](./decision-record.okf.md#adr-007), [`POD-ADR-008`](./decision-record.okf.md#adr-008)).
  3. Storage cleanup never deletes a protected or currently loaded episode ([`POD-REQ-02`](../01-product/product-spec.okf.md#req-02)).

---

## 2. Quality Attributes & Non-Functional Requirements (NFRs)

| NFR ID | Category | Target / SLA | Architectural Mechanism | Verification Link |
| :--- | :--- | :--- | :--- | :--- |
| `POD-NFR-01` | **Privacy & Data Isolation** | Keys and episode text sent only to the listener-chosen server; logs contain event codes, never free text | `ai/ServerPolicy.kt` pins origin per job; `diag/AppLogs.kt` records structured codes only | Not recorded |
| `POD-NFR-02` | **Reliability / Crash Recovery** | Detect native crashes during model load and recover without user action | `ai/CrashGuard.kt` writes a sentinel before model open; checks `ApplicationExitInfo` on next launch | Not recorded |
| `POD-NFR-03` | **Network Policy** | Honor the listener's Wi-Fi-only setting for the whole transfer, rechecked per chunk | `policy/DownloadPolicy.kt` and `policy/DownloadGate.kt` gate each download callback | Not recorded |
| `POD-NFR-04` | **Memory Pressure** | Release on-device AI engines when the system signals low memory | `RecallApp.onTrimMemory` / `onLowMemory` call `AiRuntime.unload()` | Not recorded |

---

## 3. C1–C3 Architecture Diagrams

### <a id="c1-system-context"></a>3.1 C1 — System Context Diagram

```mermaid
flowchart TB
    listener["Listener<br/>[Person]"]

    subgraph AppBoundary["Recall Pods (Android App)"]
        app["Recall Pods<br/>[Software System]"]
    end

    feed_host["Podcast Feed Hosts<br/>[External System]"]
    model_host["Model File Hosts<br/>e.g. Hugging Face<br/>[External System]"]
    local_server["Listener's Local LLM Server<br/>[External System]"]
    aicore["Android AICore<br/>[Platform Service]"]
    report_svc["AI Report Receiver<br/>[External System]"]

    listener -- "Follows shows, plays episodes, asks questions" --> app
    app -- "Fetches RSS/Atom feeds" --> feed_host
    app -- "Downloads model files" --> model_host
    app -- "Sends prompts to chosen backend" --> local_server
    app -- "On-device inference via AICore" --> aicore
    app -- "Submits AI answer reports" --> report_svc
```

### <a id="c2-container"></a>3.2 C2 — Container Diagram

```mermaid
flowchart TB
    subgraph Device["Android Device"]
        subgraph AppProcess["Recall Pods Process"]
            ui_layer["UI Layer (Compose)<br/>[Container]"]
            work_layer["WorkManager Schedulers<br/>[Container]"]
            ai_engine["AI Engine (selected runtime)<br/>[Container]"]
            playback["Media3 ExoPlayer<br/>[Container]"]
            store[("Room / SQLite<br/>[Container]")]
            files[("App Files Dir<br/>episodes/, models/<br/>[Container]")]
        end
    end

    ui_layer -- "Reads/writes episodes & shows" --> store
    ui_layer -- "Triggers playback" --> playback
    ui_layer -- "Requests AI completion" --> ai_engine
    work_layer -- "Refreshes feeds, downloads, cleans" --> store
    work_layer -- "Writes episode audio" --> files
    playback -- "Reads audio files" --> files
    ai_engine -- "Reads model files" --> files
```

### <a id="c3-component"></a>3.3 C3 — Component Diagram

```mermaid
flowchart TB
    subgraph ModuleBoundary["app.recall.pods"]
        subgraph UI["ui"]
            screens["Compose Screens & ViewModels"]
            player_ui["Player Controls"]
            model_actions["ModelActions"]
            log_dialog["LogReportDialog"]
            report_dialog["ReportDialog"]
        end

        subgraph AI["ai"]
            llm_backend["LlmBackend (interface)"]
            ai_runtime["AiRuntime (singleton)"]
            ai_session["AiSession"]
            mlkit["MlKitGenAiBackend"]
            litertlm["LiteRtLmBackend"]
            local_http["LocalHttpBackend"]
            crash_guard["CrashGuard"]
            model_catalog["ModelCatalog"]
            server_policy["ServerPolicy"]
            transcripts["Transcripts (BM25)"]
            prompt_budget["PromptBudget"]
            ai_features["Features (Summarizer, Ask)"]
            device_profiler["DeviceProfiler"]
            ai_report["AiReport"]
        end

        subgraph DATA["data"]
            store_comp["Store (Room/SQLite)"]
            sync_comp["Sync"]
            memory_saver["MemorySaver"]
        end

        subgraph FEED["feed"]
            feed_parser["FeedParser"]
            net_comp["Net"]
        end

        subgraph MODEL["model"]
            episode["Episode"]
            show["Show"]
            text_source["TextSource"]
        end

        subgraph POLICY["policy"]
            retention["Retention"]
            download_policy["DownloadPolicy"]
            download_gate["DownloadGate"]
        end

        subgraph PLAY["play"]
            playback_service["PlaybackService"]
            playback_files["PlaybackFiles"]
        end

        subgraph DIAG["diag"]
            app_logs["AppLogs"]
            error_text["ErrorText"]
        end

        subgraph WORK["work"]
            refresh_worker["RefreshWorker"]
            cleanup_worker["CleanupWorker"]
            model_download_worker["ModelDownloadWorker"]
        end
    end

    screens --> sync_comp
    screens --> ai_features
    player_ui --> playback_service
    model_actions --> ai_runtime
    log_dialog --> app_logs
    report_dialog --> ai_report

    ai_features --> ai_runtime
    ai_runtime --> llm_backend
    llm_backend --> mlkit
    llm_backend --> litertlm
    llm_backend --> local_http
    ai_runtime --> crash_guard
    ai_runtime --> model_catalog
    ai_session --> llm_backend
    server_policy --> local_http

    sync_comp --> store_comp
    sync_comp --> feed_parser
    sync_comp --> net_comp
    sync_comp --> memory_saver
    sync_comp --> retention
    sync_comp --> download_gate
    memory_saver --> retention
    memory_saver --> playback_files

    refresh_worker --> sync_comp
    cleanup_worker --> memory_saver
    model_download_worker --> net_comp
    model_download_worker --> download_gate

    playback_service --> playback_files
    playback_service --> store_comp

    transcripts --> store_comp
    prompt_budget --> ai_features
```

---

## 4. Component Responsibilities & Code Mapping

| Component (C3) | Code Path | Responsibility | Allowed Dependencies | Forbidden Dependencies |
| :--- | :--- | :--- | :--- | :--- |
| **UI** | `ui/` | Compose screens, ViewModels, player controls, model selection, log/report dialogs | `ai/`, `data/`, `play/`, `model/`, `diag/` | `work/` internals, direct network calls |
| **AI** | `ai/` | Provider-agnostic inference, crash guard, model catalog, BM25 search, prompt budgeting, server policy, AI reporting | `model/`, `diag/`, `policy/` | `ui/`, `work/`, `play/` |
| **Data** | `data/` | Persistence (Store), feed refresh orchestration (Sync), storage cleanup (MemorySaver) | `model/`, `feed/`, `policy/`, `ai/` (Transcripts), `diag/` | `ui/`, `work/`, `play/` |
| **Feed** | `feed/` | RSS/Atom parsing, HTTP fetch and download | Standard library, OkHttp | `ui/`, `ai/`, `data/`, `play/` |
| **Model** | `model/` | Pure data classes: Episode, Show, TextSource | No dependencies | All other packages |
| **Policy** | `policy/` | Retention rules, download network gating | `model/` | `ui/`, `ai/`, `data/`, `play/`, `work/` |
| **Play** | `play/` | Media3 playback service, file protection for loaded episodes | `model/` | `ui/`, `ai/`, `data/`, `work/` |
| **Diag** | `diag/` | Structured event logging, error text sanitization | No dependencies on other app packages | All other packages |
| **Work** | `work/` | WorkManager workers: feed refresh, cleanup, model download | `data/`, `policy/`, `feed/`, `ai/` | `ui/`, `play/` |

---

## 5. Cross-Cutting Architectural Concerns

- **Authentication & Authorization:** The app has no multi-tenant auth. The listener's chosen server URL and optional API key are stored in `AiPreferences` and pinned per job via `AiSession`. `ServerPolicy` ensures keys and text reach only the origin the listener selected.
- **Error Handling Strategy:** Domain errors (e.g., `AiSettingsChanged`) are typed exceptions. Infrastructure errors are caught at the `Sync` and worker boundaries, logged as event codes via `AppLogs`, and surfaced to the user through `ErrorText.describe`.
- **Idempotency & Concurrency Control:** `Sync` uses a single `Mutex` so that cleanup, feed refresh, and download cannot interleave. Episode and show IDs are never reused (`POD-ADR-004`). `AiRuntime` uses a `Mutex` for backend switching and an `AtomicLong` generation counter to detect settings changes mid-job.
- **Observability Hook Points:** `diag/AppLogs` records structured event codes (never free text, per `POD-ADR-008`). `ErrorText` sanitizes exceptions for user-facing display. `AiRuntime.lastStats` exposes inference throughput. The `LogReportDialog` lets the listener review and share logs after explicit consent.

---

## 6. Traceability Matrix (Product → Architecture → Decisions)

| Product Req ID | Architectural Component(s) | Governing Decision |
| :--- | :--- | :--- |
| `POD-REQ-01` | `data/Sync`, `policy/Retention`, `feed/FeedParser`, `work/RefreshWorker` | Not recorded |
| `POD-REQ-02` | `data/MemorySaver`, `policy/Retention`, `play/PlaybackFiles`, `work/CleanupWorker` | Not recorded |
| `POD-REQ-03` | `play/PlaybackService`, `play/PlaybackFiles`, `ui/Player` | Not recorded |
| `POD-REQ-04` | `ai/Features` (Summarizer), `ai/PromptBudget` | Not recorded |
| `POD-REQ-05` | `ai/Features` (Ask), `ai/Transcripts` (BM25) | `POD-ADR-003` |
| `POD-REQ-06` | `ai/LlmBackend`, `ai/AiRuntime`, `ai/DeviceProfiler`, `ui/ModelActions` | `POD-ADR-001` |
| `POD-REQ-07` | `work/ModelDownloadWorker`, `feed/Net`, `ai/ModelCatalog` | `POD-ADR-006` |
| `POD-REQ-08` | `policy/DownloadPolicy`, `policy/DownloadGate` | `POD-ADR-005` |
| `POD-REQ-09` | `ai/ServerPolicy`, `ai/LocalHttpBackend`, `ai/AiRuntime` (AiSession) | `POD-ADR-007` |
| `POD-REQ-10` | `diag/AppLogs`, `diag/ErrorText`, `ui/LogReportDialog` | `POD-ADR-008` |
| `POD-REQ-11` | `ai/AiReport`, `ui/ReportDialog` | Not recorded |
