---
type: solution-design
title: "Recall Pods — Solution Design"
description: "C1 to C3 diagrams, key flows, quality targets and package boundaries of the Android app."
resource: "../app/src/main/java/app/recall/pods/"
tags:
  - architecture
  - c4
  - android
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "active"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "./product-spec.okf.md"
    description: "Requirements"
  - resource: "./evidence-map.okf.md"
    description: "Code, test and commit evidence"
---

# Recall Pods — Solution Design

A single-module Kotlin app: Jetpack Compose, SQLite, WorkManager, Media3 and OkHttp. There is no backend.
The listener's data stays in the app's private storage, and AI runs behind one interface with three runtimes.

## 1. Diagrams

### <a id="c1-system-context"></a>1.1 C1 — System context

```mermaid
flowchart TB
    listener(["Listener"])
    app["<b>Recall Pods</b><br/>Android app"]
    listener --> app

    subgraph Always["Podcast services"]
        hosts["Podcast hosts<br/>feeds, audio, art, transcripts"]
        apple["Apple Podcasts directory"]
    end
    subgraph Optional["Only if the listener chooses"]
        hf["Hugging Face<br/>model files"]
        server["Listener's own model server"]
        report["Report service or email"]
    end
    aicore["Android AICore / ML Kit<br/>Gemini Nano, on the phone"]

    app -- "GET, http or https" --> hosts
    app -- "search words, https" --> apple
    app -- "GET, https" --> hf
    app -- "prompts and excerpts" --> server
    app -- "reviewed report, https" --> report
    app -- "prompts, on the phone" --> aicore
```

ML Kit sends Google its own diagnostics. The [privacy policy](../docs/legal/privacy-policy.md) covers this.

### <a id="c2-container"></a>1.2 C2 — Inside the app

```mermaid
flowchart TB
    subgraph Process["App process"]
        ui["Compose UI<br/>MainActivity, AppViewModel"]
        play["PlaybackService<br/>Media3 foreground service"]
        work["WorkManager jobs<br/>refresh, cleanup, model download"]
        ai["AI runtime<br/>AiRuntime and one active LlmBackend"]
    end
    subgraph Storage["Private app storage"]
        db[("SQLite<br/>recall-pods.db, v4")]
        audio["files/episodes/<br/>audio"]
        models["files/models/<br/>.litertlm files"]
        logs["files/logs/<br/>up to 32 KiB of events"]
        prefs["SharedPreferences<br/>settings, crash guard"]
    end
    ui --> play
    ui --> work
    ui --> ai
    ui --> db
    play --> db
    play --> audio
    work --> db
    work --> audio
    work --> models
    ai --> db
    ai --> models
    ai --> prefs
    ui --> logs
```

### <a id="c3-component"></a>1.3 C3 — Packages

*Board:* [c3-components.excalidraw.md](./diagrams/c3-components.excalidraw.md)

```mermaid
flowchart TB
    ui["ui<br/>screens and state"]
    work["work<br/>background jobs"]
    ai["ai<br/>backends, Ask, summaries"]
    play["play<br/>playback"]
    data["data<br/>store, sync, cleanup"]
    diag["diag<br/>logs and error text"]
    feed["feed<br/>RSS and HTTP"]
    policy["policy<br/>retention and network rules"]
    model["model<br/>data classes"]

    ui --> work
    ui --> ai
    ui --> play
    work --> ai
    work --> data
    ai --> data
    play --> data
    data --> diag
    data --> feed
    data --> policy
    diag --> feed
    diag --> policy
    feed --> model
```

Arrows are imports. To stay readable, the diagram leaves out direct imports that skip a layer, such as `ui` to `data`.
No package leads back to itself. `ArchitectureTest` checks this in every pull request. See
[`POD-ADR-009`](./decisions/adr-009-one-way-packages.okf.md) for the rule and the loops it removed.

## 2. Key flows

### <a id="flow-ask"></a>2.1 Ask a question

```mermaid
sequenceDiagram
    actor L as Listener
    participant VM as AppViewModel
    participant A as Ask
    participant S as Store
    participant R as AiRuntime
    participant B as LlmBackend

    L->>VM: question
    VM->>A: askStream
    loop pages of 2,000 chunks
        A->>S: chunkTextPage
        S-->>A: chunk text
        A->>A: BM25 score
    end
    alt nothing matches
        A-->>L: "I could not find anything"
    else up to 5 excerpts
        A->>R: session
        R-->>A: backend fixed for this job
        A->>A: fit question and excerpts to the context
        A-->>L: numbered sources
        A->>B: streamComplete
        loop while the settings are unchanged
            B-->>A: text so far
            A-->>L: answer with [n] citations
        end
    end
```

### <a id="flow-download"></a>2.2 Model download

```mermaid
stateDiagram-v2
    [*] --> Queued: tap Download
    Queued --> Failed: not enough storage
    Queued --> Waiting: network not allowed
    Waiting --> Queued: network or setting allows it
    Queued --> Downloading
    Downloading --> Waiting: network or setting changes, .part kept
    Downloading --> Waiting: network error, up to 20 failures
    Downloading --> Paused: Pause, .part kept
    Paused --> Queued: Download again
    Downloading --> Checking: all bytes received
    Downloading --> Failed: refused, or 20 failures
    Checking --> Failed: wrong SHA-256, file deleted
    Checking --> Ready: match, .verified written
    Ready --> [*]
    Failed --> [*]
```

### <a id="flow-crash-guard"></a>2.3 Starting a model safely

```mermaid
flowchart TD
    Start["Start a model"] --> Pick["Next accelerator<br/>GPU then CPU, or CPU only on an emulator"]
    Pick --> Mark["Save a marker to disk"]
    Mark --> Init{"Native start"}
    Init -- "works" --> Clear["Clear the marker"] --> Run["Generate"]
    Init -- "error, more to try" --> Fail["Mark this one failed"] --> Pick
    Init -- "error on CPU" --> Msg["Explain what to do"]
    Init -- "process dies" --> Next["Next launch finds the marker"]
    Next --> Crash{"Was it a crash<br/>or a freeze?"}
    Crash -- "yes" --> Block["Skip that accelerator,<br/>or that file if on CPU"]
    Crash -- "no" --> Ignore["Clear the marker"]
```

### <a id="flow-privacy"></a>2.4 Where private data can go

```mermaid
flowchart LR
    subgraph Phone["Stays on the phone"]
        lib["Library, positions,<br/>transcripts, summaries"]
        key["API key and its origin"]
        log["Event-code log"]
    end
    lib -- "question and excerpts" --> pick{"Selected AI"}
    pick -- "LiteRT-LM or Gemini Nano" --> local["Runs on the phone"]
    pick -- "own server" --> pol{"ServerPolicy"}
    key --> pol
    pol -- "allowed address and matching origin" --> srv["That server only,<br/>no redirects"]
    pol -- "anything else" --> stop["Nothing is sent"]
    log -- "listener reviews it" --> mail["Email draft or clipboard"]
```

## 3. Quality targets

| ID | Target | How | Evidence |
| :--- | :--- | :--- | :--- |
| <a id="nfr-01"></a>`POD-NFR-01` | Private text and keys never reach an unintended host or log | `ServerPolicy`, `AiSession`, event codes | [`POD-TC-09`](./test-spec.okf.md#tc-09), [`POD-TC-10`](./test-spec.okf.md#tc-10) |
| <a id="nfr-02"></a>`POD-NFR-02` | Search doesn't freeze the screen in a large library | Pages read on IO, scored off the main thread | 50,000 chunks took 1.5 s on an emulator debug build, down from about 14.6 s (#4). Not timed on a phone |
| <a id="nfr-03"></a>`POD-NFR-03` | A native crash doesn't repeat on every launch | Crash guard | [`POD-TC-13`](./test-spec.okf.md#tc-13) |
| <a id="nfr-04"></a>`POD-NFR-04` | Models don't hold memory when idle | Unloaded after 150 s idle, in the background and on low memory | Code only. No automated test |
| <a id="nfr-05"></a>`POD-NFR-05` | Usable at 200% text and 360 dp width | Reflowing actions, 48 dp targets | Manual emulator checks (#1) |
| <a id="nfr-06"></a>`POD-NFR-06` | One response can't exhaust memory | Limits of 24 MB for feeds and 8 MB for other text, after decompression | [`POD-TC-05`](./test-spec.okf.md#tc-05) |

## <a id="component-mapping"></a>4. Package responsibilities

| Package | Owns | Notable types |
| :--- | :--- | :--- |
| `ui` | Screens, navigation, messages, player connection | `AppViewModel`, `ModelActions`, `SpecificEpisodesDialog` |
| `work` | Scheduling, retry and foreground work | `RefreshWorker`, `CleanupWorker`, `ModelDownloadWorker` |
| `ai` | Backends, device fit, prompts, search ranking, reports | `LlmBackend`, `AiRuntime`, `Ask`, `Summarizer`, `CrashGuard` |
| `play` | Media session, saved positions, who may load audio | `PlaybackService`, `mayLoadMedia` |
| `data` | Database, feed sync, file cleanup | `Store`, `Sync`, `MemorySaver` |
| `diag` | Local log, crash report, plain error messages | `AppLogs`, `ErrorText` |
| `feed` | RSS and transcript parsing, HTTP, directory search, checked downloads | `FeedParser`, `Transcripts`, `Net` |
| `policy` | Decisions about files, shows, episode picking and networks | `Retention`, `ShowRemoval`, `EpisodePicker`, `PlaybackFiles`, `DownloadPolicy`, `DownloadGate` |
| `model` | Data classes with no logic or Android types | `Show`, `Episode`, `Chunk` |

`Sync` holds one lock around refresh, download, cleanup and unfollow, so they can't race over the same files.
