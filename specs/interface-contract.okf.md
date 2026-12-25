---
type: interface-contract
title: "Recall Pods — Interface Contract"
description: "The internal AI backend interface and every outbound request the app can make."
resource: "../app/src/main/java/app/recall/pods/"
tags:
  - interface-contract
  - http
  - ai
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
  - resource: "./solution-design.okf.md"
    description: "Architecture"
---

# Recall Pods — Interface Contract

The app exposes no network API. This covers the interface its AI features depend on, and what it sends out.

## 1. `LlmBackend`

Defined in [`ai/LlmBackend.kt`](../app/src/main/java/app/recall/pods/ai/LlmBackend.kt). Decision: [`POD-ADR-001`](./decisions/adr-001-swappable-llm-backends.okf.md).

| Member | Contract |
| :--- | :--- |
| `status()` | `Ready`, `NeedsDownload(bytes)` or `Unavailable(reason)`. The reason can be shown to the listener |
| `streamComplete(request)` | Each value is the **whole cleaned answer so far**, not the next piece. Reasoning tags are removed. An unfinished stream throws; it never passes for a complete answer |
| `contextTokens` | What prompts must fit, including the reply |
| `unload()` | Frees memory. The next request loads the model again |

| Runtime | Class | Context used | Needs |
| :--- | :--- | :--- | :--- |
| Gemini Nano | `MlKitGenAiBackend` | 4,096 | Android AICore |
| LiteRT-LM | `LiteRtLmBackend` | The model's limit, capped at 2,048, 4,096 or 8,192 by device memory | 64-bit phone and a `.litertlm` file |
| Own server | `LocalHttpBackend` | 8,192 (assumed, not read from the server) | An allowed address and a model name |

Features take an `AiSession` from `AiRuntime.session()`. It fixes the backend for one job and throws `AiSettingsChanged` if the settings change.

## 2. Outbound requests

| ID | Request | Carries | When |
| :--- | :--- | :--- | :--- |
| <a id="ep-01"></a>`POD-EP-01` | `GET` feed, at most 24 MB | Feed address, app user agent | Follow, refresh |
| <a id="ep-02"></a>`POD-EP-02` | `GET` transcript or pasted page, at most 8 MB | Its address | Indexing, Add |
| <a id="ep-03"></a>`POD-EP-03` | `GET` audio or artwork | Its address | Download, stream, display |
| <a id="ep-04"></a>`POD-EP-04` | `GET https://itunes.apple.com/search` or `/lookup` | Search words, or a podcast id | Add |
| <a id="ep-05"></a>`POD-EP-05` | `GET` model file at a pinned Hugging Face revision | `Range` when resuming. No token for built-in models | Model download |
| <a id="ep-06"></a>`POD-EP-06` | `GET {server}/api/tags`, then `/v1/models` if that gives nothing | API key, if allowed | Checking a server |
| <a id="ep-07"></a>`POD-EP-07` | `POST {server}/v1/chat/completions` | Model, system text, prompt, temperature, `stream: true`; API key, if allowed | Ask, summaries, search rewording |
| <a id="ep-08"></a>`POD-EP-08` | `POST` to the `RECALL_REPORT_URL` set at build time. Not set for 0.1.3, so the app opens an email draft | Six fields: `kind`, `reason`, `note`, `output`, `model`, `appVersion`; an `Idempotency-Key` | The listener sends a report |

Google's ML Kit library makes its own requests, which the app doesn't control.

### Rules for model servers (`POD-EP-06`, `POD-EP-07`)

| Address | No key | With a key |
| :--- | :--- | :--- |
| `https://` anywhere | Allowed | Allowed if the key was entered for this scheme, host and port |
| `http://` on this phone | Allowed | Allowed if the key was entered for this address |
| `http://` on the home network | Allowed | Refused |
| `http://` elsewhere | Refused | Refused |

Redirects are never followed. A streamed answer is complete only after `[DONE]` or a `finish_reason`.

## 3. Errors

| Type | Meaning | What happens |
| :--- | :--- | :--- |
| `HttpError(status)` | Error status. The message never has the address | Can be retried |
| `DownloadRejected(status?)` | A 4xx other than 408 or 429, or a wrong checksum when there is no status | Not retried |
| `ResponseTooLarge` | Over the text limit after decompression | Refused |
| `WifiOnlyBlocked(reason)` | The download setting doesn't allow this network | Waits. Not a failure |
| `ServerBlocked` | The address or key breaks the server rules | Nothing is sent |
| `ModelOpenFailed` | A model file can't be opened or started | A message says what to do |
| `ReportNotAccepted(code)` | The report service didn't answer 2xx | The listener can retry with the same id |
