# Recall Pods — Universal, Provider-Agnostic Local AI Plan (Play Store Ready)

## Vision & Design Principles

Recall Pods (`app.recall.pods`) is designed as a **generic, Play Store–ready local-first podcast app** that works across **all Android devices**—from 4–6 GB mid-range phones up to 16 GB flagships—without locking the app to a single phone, chip, or AI vendor.

Core architectural principles:
1. **Provider- & runtime-agnostic AI:** Features (`Discover`, `Summarizer`, `Ask`, `Transcription`) talk only to clean local interfaces (`LlmBackend`, `AsrBackend`, `EmbeddingBackend`)—never directly to Gemma, Tensor, or a single SDK. Users (and auto-configuration) can choose models from **Google**, **IBM (Granite)**, **PrismML (Bonsai)**, **Meta/Qwen/Mistral**, or any local OpenAI-compatible runtime.
2. **Device-adaptive tiers:** At runtime, a `DeviceProfiler` inspects RAM, free storage, CPU ABI, GPU/NPU capabilities, and Android AICore availability to recommend the right model tier automatically—and degrades gracefully on low-RAM phones so the core podcast app always works smoothly.
3. **Crash-safe across Android OEMs:** Android hardware (Qualcomm Snapdragon, Google Tensor, Samsung Exynos, MediaTek Dimensity) has uneven GPU/NPU driver behavior. Native backend initialization uses a persisted **crash-guard sentinel**: if an accelerator crashes natively on a device, the next launch automatically falls back to CPU rather than crash-looping.
4. **Play Store & future iOS App Store ready:** Keep the base `.aab` small (no bundled GB weights), verify **16 KB memory page-size alignment** on all native `.so` libraries, surface proper model licenses/disclosures, and keep domain logic (`policy`, `feed`, `ai/retrieval`, `catalog`) pure Kotlin so it can be shared later via Kotlin Multiplatform (KMP) if expanded to iOS.

---

## Current Codebase Baseline

Already built:
- RSS parser ([FeedParser.kt](../../app/src/main/java/app/recall/pods/feed/FeedParser.kt)), SQLite store ([Store.kt](../../app/src/main/java/app/recall/pods/data/Store.kt)), retention policy ([Retention.kt](../../app/src/main/java/app/recall/pods/policy/Retention.kt)), 6-hour Wi-Fi sync ([RefreshWorker.kt](../../app/src/main/java/app/recall/pods/work/RefreshWorker.kt)), Media3 playback ([PlaybackService.kt](../../app/src/main/java/app/recall/pods/play/PlaybackService.kt)).
- Initial LiteRT-LM integration in [LocalLlm.kt](../../app/src/main/java/app/recall/pods/ai/LocalLlm.kt) (currently hardcoded to a single `gemma-4-E2B-it.litertlm` URL and `Engine` singleton).

Gaps to solve for a universal Play Store release:
- Hardcoded single vendor/model (`LocalLlm` object) with no device RAM profiling, no streaming, no idle/memory-pressure unload, and no resumable foreground download.
- No on-device transcription (most RSS feeds lack `<podcast:transcript>`).
- In-RAM full-table BM25 scan ([Transcripts.kt](https://github.com/FerozeKuraishi/recall-pods-android/blob/9fc78b0/app/src/main/java/app/recall/pods/ai/Transcripts.kt)) that will not scale across large libraries or semantic queries.
- Existing bugs:
  - Synchronous main-thread SQLite reads in Compose ([Screens.kt](../../app/src/main/java/app/recall/pods/ui/Screens.kt), [MainActivity.kt](../../app/src/main/java/app/recall/pods/MainActivity.kt)).
  - Play-then-seek race on Ask citations ([Player.kt](../../app/src/main/java/app/recall/pods/ui/Player.kt), [Screens.kt](../../app/src/main/java/app/recall/pods/ui/Screens.kt)).
  - Missing pause-position save and post-playback retention trigger ([PlaybackService.kt](../../app/src/main/java/app/recall/pods/play/PlaybackService.kt)).
  - `has_transcript` conflating feed transcripts with show notes ([Sync.kt](../../app/src/main/java/app/recall/pods/data/Sync.kt)).
  - Missing `FOREGROUND_SERVICE_DATA_SYNC` declaration in [AndroidManifest.xml](../../app/src/main/AndroidManifest.xml) for WorkManager foreground downloads/transcription on Android 14+.
- **First local run on 2026-11-21.** Before that, the working tree did not compile: `AppViewModel.setMemorySettings()` had the same JVM signature as the `memorySettings` property's private setter, and was renamed to `updateMemorySettings()`. Unit tests and `assembleDebug` pass, and the app installs and launches without crashing on the `RecallPods_API36` x86_64 emulator. Subscribing, playback, background work and the on-device model are **still untested on a device**.

---

## Phase 0 — Run Locally (Developer Loop)
*Goal: anyone with the repo can build, install and run the app on an emulator or phone with one command, before any Phase 1 refactor. Every later phase is verified this way.*

### Host baseline (this machine)
| Item | Value |
| :--- | :--- |
| Android SDK | `E:\android-sdk` (`sdk.dir` in `local.properties`, git-ignored) |
| JDK 17 | `E:\android-sdk\jdk\jdk-17.0.20.1+1`. It is **not on PATH**, so `gradlew` fails unless `JAVA_HOME` is set. The run script sets it. |
| Build | AGP 9.4.1, Gradle 9.8.0, Kotlin 2.4.20, compileSdk 37, targetSdk 36, minSdk 31 |
| Host | Ryzen 9 (x86_64), 32 GB RAM, hypervisor present: x86_64 emulator images run accelerated through WHPX |
| Native ABIs | LiteRT-LM 0.17.1 ships **`arm64-v8a` and `x86_64`**, so the on-device model also runs on an x86_64 emulator (CPU) |

### One command: [scripts/run-local.ps1](../../scripts/run-local.ps1)
```powershell
./scripts/run-local.ps1 -SetupEmulator          # one time: emulator + system-images;android-36;google_apis;x86_64 + AVD "RecallPods_API36" (8 GB RAM, 16 GB data)
./scripts/run-local.ps1                         # tests -> assembleDebug -> boot AVD or use attached phone -> install -> launch
./scripts/run-local.ps1 -ModelPath <file.litertlm> -Logcat   # sideload the 2.6 GB model, tail app logs
./scripts/run-local.ps1 -SetupEmulator -PageSize16k          # system-images;android-36;google_apis_ps16k;x86_64 (Play 16 KB check)
./scripts/run-local.ps1 -Serial <adb serial> -SkipTests      # physical phone over USB / Wireless debugging
```
The script finds the SDK and JDK, accepts SDK licenses, checks emulator acceleration (it warns if *Windows Hypervisor Platform* is off), waits for `sys.boot_completed`, grants `POST_NOTIFICATIONS`, prints device ABI and page size, and launches `app.recall.pods/.MainActivity`.

### Phase 0 progress (completed 2026-11-22)
1. **Debug model sideload:** [scripts/run-local.ps1](../../scripts/run-local.ps1) accepts any `.litertlm` filename via `-ModelPath` and streams it into `files/models/`.
2. **Force-CPU debug switch & crash-guard sentinel:** Implemented in [CrashGuard.kt](../../app/src/main/java/app/recall/pods/ai/CrashGuard.kt) and [LiteRtLmBackend.kt](../../app/src/main/java/app/recall/pods/ai/LiteRtLmBackend.kt). Emulators default safely to CPU in `AUTO` mode; `-Backend cpu|gpu|npu|auto` sets `debug.recall.backend`; synchronous commit sentinels auto-demote crashed GPU/NPU drivers on the next launch.
3. **Local AI without a bundled model file:** `LocalHttpBackend` ([LocalHttpBackend.kt](../../app/src/main/java/app/recall/pods/ai/LocalHttpBackend.kt)) streams from any OpenAI-compatible `127.0.0.1` / LAN server, and `scripts/run-local.ps1 -ReversePort 11434` sets up `adb reverse`.
4. **Debug build identity:** `applicationIdSuffix = ".debug"`, `versionNameSuffix = "-debug"`, and `"Recall Pods (Debug)"` label added in [app/build.gradle.kts](../../app/build.gradle.kts); `$Package` updated in `scripts/run-local.ps1`.
5. **Fast feedback for background work:** Debug-only **Developer tools** card added in [MemorySaverScreen.kt](../../app/src/main/java/app/recall/pods/ui/MemorySaverScreen.kt) to enqueue `RefreshWorker`, `CleanupWorker`, or unload AI RAM on demand.
6. **Gradle hygiene:** `org.gradle.configuration-cache=true` enabled in [gradle.properties](../../gradle.properties). (Remaining Gradle 11 deprecation warning comes from AGP 9.4.1 internals `Configuration.setVisible(boolean)`, not project scripts.)
7. **Smoke checklist:** Verified on `RecallPods_API36` emulator (launch, Models & providers hub, Storage/Developer tools, podcast search/subscribe/download/play). Still to verify on physical Pixel 11 Pro with live Gemma 4 / AICore inference.

---

## Provider-Agnostic Architecture

```mermaid
flowchart TD
    subgraph AppLayer["App Features (Pure Logic, Vendor-Neutral)"]
        Discover["Discover (Query Rewrite)"]
        Summ["Summarizer (Map-Reduce)"]
        Ask["Ask (Hybrid RAG + Citations)"]
        Trans["Episode Transcriber"]
    end

    subgraph Abstractions["Pluggable Local AI Interfaces + DeviceProfiler"]
        LlmApi["LlmBackend (streamComplete, unload, capabilities)"]
        AsrApi["AsrBackend (transcribePcmStream -> Timed Segments)"]
        EmbApi["EmbeddingBackend (embedText -> FloatArray)"]
        Catalog["ModelCatalog + Resumable Download / Local Import"]
    end

    subgraph LlmProviders["LLM Backends (Selectable / Auto-Matched)"]
        MLKit["Google ML Kit GenAI (System Gemini Nano, 0 MB)"]
        LiteRT["LiteRT-LM (.litertlm: Gemma 4, IBM Granite 4.0, Qwen)"]
        LlamaCpp["llama.cpp / GGUF (IBM Granite, Qwen, Llama + PrismML Bonsai 1-bit)"]
        Onnx["ONNX Runtime GenAI (Optional: IBM Granite / Phi ONNX)"]
        LocalHttp["Local OpenAI-Compatible Endpoint (127.0.0.1 / LAN)"]
    end

    subgraph AsrEmbProviders["ASR & Embedding Backends"]
        Sherpa["sherpa-onnx + Silero VAD (Parakeet-TDT / Whisper INT8)"]
        GemmaAudio["Multimodal Audio Fallback (Gemma 4 Audio)"]
        EmbGemma["EmbeddingGemma (LiteRT) / MiniLM (ONNX)"]
    end

    Discover --> LlmApi
    Summ --> LlmApi
    Ask --> LlmApi
    Ask --> EmbApi
    Trans --> AsrApi

    Catalog --> LlmProviders
    Catalog --> AsrEmbProviders

    LlmApi --> MLKit
    LlmApi --> LiteRT
    LlmApi --> LlamaCpp
    LlmApi --> Onnx
    LlmApi --> LocalHttp

    AsrApi --> Sherpa
    AsrApi --> GemmaAudio
    EmbApi --> EmbGemma
```

### Supported Providers & Auto-Tiering Across Devices

| Device Tier | Typical Phones | Recommended Default LLM | Alternative Providers Supported | Transcription / Search |
| :--- | :--- | :--- | :--- | :--- |
| **AICore Flagship (Zero-Download)** | Pixels, Galaxy S flagships, OEMs with AICore | **Google Gemini Nano** via ML Kit GenAI (0 MB download, instant start) | Upgrade anytime to Gemma 4, IBM Granite, PrismML Bonsai, or any GGUF/LiteRT model | Parakeet-TDT 0.6B INT8 + FTS5 + EmbeddingGemma |
| **High RAM (12–16 GB)** | 16 GB Pixel 11 Pro, flagship Snapdragon/Dimensity | **Gemma 4 E2B / E4B** (`.litertlm`) or **PrismML Bonsai 8B** (1-bit GGUF) | Any `.litertlm` / `.gguf` (IBM Granite, Qwen, Llama, Mistral) | Parakeet-TDT 0.6B INT8 + FTS5 + EmbeddingGemma |
| **Mid-Range (6–8 GB)** | Mainstream Android phones | **IBM Granite 4.0 1B** or **Gemma 4 E2B** / **PrismML Bonsai 1.7B–4B** (1-bit) | Smaller Q4 GGUF / `.litertlm` models (~700 MB – 2.5 GB) | Whisper Base INT8 or Parakeet-TDT + FTS5 (embeddings optional) |
| **Entry / Low RAM (≤4 GB)** | Older or budget devices | **IBM Granite 4.0 350M** (~300 MB) or **Local/LAN Endpoint** or **AI Off** | Core podcast player + FTS5 keyword search works with 0 AI RAM | Feed transcripts + Whisper Tiny INT8 (optional) + FTS5 |

> **PrismML (Bonsai 1-bit / Ternary) Compatibility Detail:** PrismML's `Q1_0` / `TQ1_0` GGUF models require custom inline dequantization/rotation kernels from PrismML's `llama.cpp` fork rather than vanilla upstream `llama.cpp`. With the pluggable `LlmBackend` design, PrismML models work in two ways:
> 1. **In-app** by building the optional `LlamaCppBackend` native module from PrismML's kernel-enabled fork (with 16 KB page alignment), and
> 2. **Immediately** via `LocalHttpBackend` against any local/Termux OpenAI-compatible server—which also future-proofs the app for any new quantization format or vendor before a dedicated native SDK exists.

---

## Phased Implementation Plan

### Phase 1 — Pluggable AI Core, Device Profiler, Model Manager & Bug Fixes *(Implemented 2026-11-22; unit-tested & emulator-verified; physical Pixel 11 Pro AI test next)*
*Goal: Refactor the current codebase into a vendor-neutral foundation, fix existing bugs, and verify end-to-end on real hardware plus constrained-RAM emulators.*

1. **Provider Abstraction Layer (`LlmBackend.kt`, `ModelCatalog.kt`, `DeviceProfiler.kt`, `CrashGuard.kt`, `AiRuntime.kt`)** — **Done**
   - Vendor-neutral `LlmBackend` / `ModelSpec` / `CompletionRequest` / `BackendStatus` contract, plus `DeviceProfiler` RAM/ABI/storage tiering and synchronous-commit `CrashGuard` sentinel.
2. **Initial Three LLM Backends (`LiteRtLmBackend.kt`, `MlKitGenAiBackend.kt`, `LocalHttpBackend.kt`)** — **Done**
   - `LiteRtLmBackend`: `.litertlm` streaming (`sendMessageAsync`), idle auto-unload (2.5 min), `RecallApp.onTrimMemory` eviction, and crash-safe NPU/GPU/CPU fallback for Google Gemma 4 E2B/E4B, IBM Granite 4.0, and imported `.litertlm` files.
   - `MlKitGenAiBackend`: zero-download Gemini Nano via `com.google.mlkit:genai-prompt:1.0.0-beta4` with safe `FeatureStatus` detection.
   - `LocalHttpBackend`: OkHttp SSE streaming client for any OpenAI-compatible `127.0.0.1` / LAN server (Ollama, LM Studio, Termux PrismML Bonsai `llama-server`).
3. **Resilient Model Manager (`ModelDownloadWorker.kt`, `AiModelsDialog.kt`, [Net.kt](../../app/src/main/java/app/recall/pods/feed/Net.kt))** — **Done**
   - WorkManager foreground download (`FOREGROUND_SERVICE_DATA_SYNC`) with HTTP `Range` resume, free-space check, optional Hugging Face token, SHA-256 verification, and `OpenDocument` `.litertlm` import.
4. **Core Bug Fixes** — **Done**
   - Moved synchronous SQLite reads off the Compose main thread ([AppViewModel.kt](../../app/src/main/java/app/recall/pods/ui/AppViewModel.kt), [MainActivity.kt](../../app/src/main/java/app/recall/pods/MainActivity.kt), [Screens.kt](../../app/src/main/java/app/recall/pods/ui/Screens.kt)).
   - Fixed Ask citation play-then-seek race via `startPositionMs` in [Player.kt](../../app/src/main/java/app/recall/pods/ui/Player.kt).
   - Added pause-position persistence and post-playback `Sync.applyPolicy` off main thread in [PlaybackService.kt](../../app/src/main/java/app/recall/pods/play/PlaybackService.kt).
   - Upgraded SQLite DB to v3 in [Store.kt](../../app/src/main/java/app/recall/pods/data/Store.kt) with `text_source` (`NONE`/`SHOW_NOTES`/`FEED_TRANSCRIPT`/`LOCAL_STT`) and `transcription_status`.
   - Added unit tests (`DeviceProfilerTest`, `CrashGuardTest`, `AiUtilsTest` — 27 total passing JVM tests).

---

### Phase 2 — Universal GGUF, IBM Granite & PrismML 1-Bit Engine Support
*Goal: Unlock the full open-weights ecosystem (GGUF, IBM Granite, PrismML Bonsai 1-bit/ternary, ONNX) without bloating the base Play Store download.*

1. **`LlamaCppBackend` (Delivered as a Play Dynamic Feature / Optional Module)**
   - Wraps `llama.cpp` via JNI (compiled with NDK r28+ and **16 KB ELF page alignment**) supporting standard GGUF models (**IBM Granite 4.0**, **Qwen**, **Llama**, **SmolLM**) **and** PrismML's `Q1_0`/`TQ1_0` kernels for **Bonsai** 1-bit/ternary models.
   - Packaging it as an on-demand **Play Feature Delivery** module ensures users on ML Kit or LiteRT-LM do not download extra native C++ libraries unless they pick a GGUF/PrismML model.
2. **Model-Aware Prompting & Context Budgeting ([Features.kt](../../app/src/main/java/app/recall/pods/ai/Features.kt))**
   - Dynamically scale summarization chunk size (`WINDOW`), `MAX_WINDOWS`, and Ask top-K excerpt lengths based on the active model's context window (e.g., 2K–4K for 350M–1B models vs. 8K–16K for Gemma 4 / Bonsai 8B).
   - Clean reasoning-tag stripping across model families (`<think>...</think>`, `<thought>...</thought>`, etc.).
3. **Optional `OnnxGenAiBackend`**
   - Add ONNX Runtime GenAI support if needed for ONNX-packaged **IBM Granite** / **Phi** models, sharing the ONNX native runtime footprint with Phase 3's speech engine.

---

### Phase 3 — Universal On-Device Transcription (`AsrBackend`)
*Goal: Give every Android phone offline podcast transcription so Ask & Summarize work on full spoken episodes, not just show notes.*

1. **Standard Android Audio Decoder (`AudioDecoder.kt`)**
   - Uses built-in `MediaExtractor` + `MediaCodec` (API 31+) to decode MP3/M4A/AAC/OGG into streaming 16 kHz mono PCM—zero FFmpeg binary size.
2. **Pluggable `AsrBackend` with Device-Tiered Models**
   - **Primary (`SherpaOnnxAsrBackend`):** `sherpa-onnx` + **Silero VAD** supporting:
     - **NVIDIA Parakeet-TDT 0.6B INT8** (~600 MB, best speed/accuracy for 6 GB+ phones)
     - **Whisper Base / Tiny INT8** (~75–150 MB, lightweight fallback for 4 GB phones & broader language coverage)
   - **Optional (`LiteRtAudioAsrBackend`):** Benchmark **Gemma 4 native audio** (`Content.AudioBytes` on 30 s VAD chunks) for users who want zero extra ASR model downloads when Gemma 4 is already installed.
3. **Background Queue (`TranscribeWorker.kt`)**
   - `WorkManager` foreground worker with progress notification, pause/cancel, default **Charging + Battery Not Low** auto-transcribe policy, and manual "Transcribe on device" button on any downloaded episode.

---

### Phase 4 — Scalable Hybrid Local Search ("Ask" v2)
*Goal: Fast, accurate local retrieval across thousands of chunks on every device tier.*

1. **SQLite FTS5 (`chunks_fts`) — Universal Baseline**
   - Instant sub-millisecond lexical search across all phones with zero extra RAM (replaces the full-table scan in [Transcripts.kt](https://github.com/FerozeKuraishi/recall-pods-android/blob/9fc78b0/app/src/main/java/app/recall/pods/ai/Transcripts.kt)).
2. **Optional On-Device Semantic Embeddings (`EmbeddingBackend`)**
   - Pluggable embedder supporting **EmbeddingGemma** (LiteRT, Matryoshka 256-dim) or **MiniLM** (ONNX, tiny fallback for mid-range phones), storing quantized vectors as compact SQLite `BLOB`s.
   - Combines FTS5 + cosine similarity via **Reciprocal Rank Fusion (RRF)**; cleanly falls back to FTS5-only on low-RAM phones or when embeddings are disabled.
3. **Improved Ask UX**
   - Filter by **All episodes / Show / Single episode**, stream cited answers live, display exact timestamps (`14:22`) that jump straight into `PlaybackService`.

---

### Phase 5 — Local Portability & Google Play Store Launch Readiness
*Goal: Polish user controls, offline independence, and pass every Google Play Console technical & policy check.*

1. **100% Offline Independence**
   - **Local audio import** (`.mp3`/`.m4a`/`.wav` voice notes, lectures) into a local "Imported Audio" collection.
   - **OPML import / export** for subscriptions.
   - **Settings & Storage screen:** Model hub (switch provider/model, view RAM fit, download/import/delete), storage breakdown (Audio / Models / Transcripts), retention toggle ("Keep transcripts after deleting audio"), transcription constraints, and local backup export/import (plus optional LAN sync with desktop Recall).
2. **Google Play Store Technical & Policy Checklist**
   - **16 KB page-size verification:** Audit every `.so` in the release `.aab` with `readelf` / APK Analyzer and test on an Android **16 KB page-size emulator image** + physical devices.
   - **Play for On-Device AI & Play Feature Delivery:** Package optional native runtimes (`llama.cpp`, `sherpa-onnx`) as dynamic feature modules and evaluate **Play for On-Device AI** packs for zero-config delivery of default small models, keeping the base `.aab` lean (<30–40 MB).
   - **Multi-device OEM testing matrix:** Test on flagship 16 GB hardware (e.g., Pixel 11 Pro), plus **4 GB**, **6 GB**, and **8 GB** emulators (with and without AICore) to verify auto-tiering, crash-guard fallback, and low-RAM graceful degradation.
   - **Play Policy & Licensing:** Clear Data Safety declarations (on-device processing, no personal data sent to AI servers), model attribution & license acceptance (Gemma Terms of Use, Apache 2.0 for IBM Granite / Parakeet, PrismML license), and in-app AI accuracy disclaimer + feedback/report mechanism.
   - **Future iOS App Store Readiness:** Keep pure Kotlin domain packages (`policy`, `feed`, `retrieval`, `catalog`, `prompts`) free of `android.*` imports so a future KMP shared core can drive an iOS SwiftUI app backed by Apple Foundation Models / MLX / CoreML / `llama.cpp`.

---

## Verification Plan

- **Unit Tests (`./gradlew :app:testDebugUnitTest`):**
  - `DeviceProfiler` tier classification (4 GB / 6 GB / 8 GB / 16 GB, with/without AICore, 32-bit vs 64-bit).
  - `CrashGuard` sentinel auto-demotion logic.
  - DB v1 -> v2 migration (`text_source`, `transcription_status`, `chunks_fts`, embeddings).
  - `ModelCatalog` integrity & HTTP Range resume + SHA-256 verification.
  - Hybrid RRF ranking & FTS5-only fallback; OPML import/export; existing `FeedParserTest`, `RetentionTest`, `TranscriptsTest`.
- **Local run (every change):** `./scripts/run-local.ps1` plus the Phase 0 smoke checklist. Emulator RAM can be set per AVD (`-RamMb 4096` / `6144` / `8192` with `-Avd <name> -SetupEmulator`) to imitate the device tiers below.
- **Device & Emulator Matrix:**
  - **16 GB Flagship (Pixel 11 Pro):** Full suite—AICore Gemini Nano (0 MB), LiteRT-LM Gemma 4 E2B/E4B & IBM Granite, streaming Summarize/Ask, background playback under load, 60-min Parakeet-TDT transcription, airplane mode end-to-end.
  - **4 GB & 8 GB Android Emulators (incl. 16 KB page-size image `system-images;android-36;google_apis_ps16k;x86_64`):** Note that the x86_64 emulator tests the x86_64 `.so` files, not arm64; 16 KB alignment of the arm64 libraries is still checked with `readelf` on the `.aab` and on a physical device. Verify recommended model tiering, OOM safety (`onTrimMemory` eviction), 16 KB alignment with zero crashes, and graceful low-RAM behavior.

---

## Open Questions for Review

1. **Provider rollout order:** Start Phase 1 with `LiteRtLmBackend` (Gemma 4 + IBM Granite `.litertlm`) + `MlKitGenAiBackend` (zero-download Gemini Nano where available) + `LocalHttpBackend` (`127.0.0.1` OpenAI-compatible client for PrismML/Termux/any local server), then add the native `LlamaCppBackend` (GGUF + PrismML `Q1_0`/`TQ1_0` kernels as a Play Dynamic Feature module) in Phase 2?
2. **Model distribution:** Start with resumable HTTPS downloads + SHA-256 verification + local file import (works everywhere immediately), then layer **Play for On-Device AI** packs in Phase 5 for the Play Console release?
3. **Transcript retention:** Keep lightweight transcripts & summaries searchable in SQLite after auto-deleting MP3 audio files (default **On**, toggleable in Settings)?
