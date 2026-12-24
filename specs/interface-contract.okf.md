---
type: interface-contract
title: "POD — Interface & Event Contracts"
description: "Canonical specification of the internal LlmBackend contract, outbound HTTP calls, error taxonomies, and security invariants."
resource: "app/src/main/java/app/recall/pods/"
tags:
  - interface-contract
  - api
  - events
  - schema
  - phase-2
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "draft"
  contract_version: "0.1.0"
generated:
  by: "agent/qwen4-35b-a3b"
  at: "2026-12-24T18:00:00Z"
sources:
  - resource: "./evidence-map.okf.md"
    description: "Requirement, code, test and commit evidence"
---

# POD — Interface & Event Contracts

> **Contract-First Rule for Agents:**
> 1. Never introduce breaking changes (removing fields, renaming keys, tightening input types, or changing error codes) without bumping `contract_version` and recording a MADR decision in [`decision-record.okf.md`](./decision-record.okf.md).
> 2. Keep machine-readable schema files (OpenAPI, Protobuf, JSON Schema) strictly synchronized with this specification.

---

## 1. Synchronous API Contracts

The app exposes no inbound HTTP API. All HTTP activity is outbound.

---

## 2. Internal Module Port Interfaces

### <a id="llm-backend"></a>2.1 `LlmBackend` — Provider-Agnostic Inference Contract

* **Traces To:** [`POD-REQ-06`](./evidence-map.okf.md#2-requirements) ([`POD-ADR-001`](./evidence-map.okf.md#3-decisions))
* **File:** `ai/LlmBackend.kt`
* **Implementations:** `LocalHttpBackend` (HTTP), MLKit GenAI (AICore), LiteRT-LM (on-device)

#### 2.1.1 Interface Surface

| Member | Type | Contract |
| :--- | :--- | :--- |
| `id` | `String` | Stable identifier for the backend (e.g. `ModelCatalog.LOCAL_HTTP_ID`) |
| `displayName` | `String` | Human-readable label shown in the model picker |
| `contextTokens` | `Int` | Maximum context window the backend accepts |
| `activeAcceleratorLabel` | `String` | Current accelerator or server address |
| `status()` | `suspend fun` → `BackendStatus` | Returns `Ready`, `NeedsDownload(bytes)`, or `Unavailable(reason)` |
| `streamComplete(req)` | `fun` → `Flow<String>` | Emits cumulative cleaned text snapshots as generation progresses |
| `unload()` | `suspend fun` | Releases any held resources; no-op for stateless backends |

#### 2.1.2 Supporting Types

| Type | Kind | Fields / Variants |
| :--- | :--- | :--- |
| `RuntimeKind` | `enum` | `MLKIT_GENAI`, `LITERT_LM`, `LOCAL_HTTP` |
| `Accelerator` | `enum` | `AUTO`, `NPU`, `GPU`, `CPU` |
| `Compatibility` | `enum` | `RECOMMENDED`, `COMPATIBLE`, `LOW_RAM`, `UNSUPPORTED` |
| `ModelSpec` | `data class` | `id`, `displayName`, `provider`, `runtime`, `fileName?`, `downloadUrl?`, `sizeBytes`, `minRamMb`, `contextTokens`, `licenseName`, `licenseUrl`, `sha256?`, `notes`, `requiresToken` |
| `CompletionRequest` | `data class` | `system`, `prompt`, `temperature` (default 0.3), `maxOutputTokens?`, `fast` (default false) |
| `BackendStatus` | `sealed interface` | `Ready`, `NeedsDownload(bytes: Long)`, `Unavailable(reason: String)` |
| `InferenceStats` | `data class` | `backendLabel`, `charsPerSecond`, `elapsedMs` |

#### 2.1.3 Extension Functions

| Function | Signature | Behavior |
| :--- | :--- | :--- |
| `complete` | `suspend fun LlmBackend.complete(req): String` | Collects `streamComplete` to the last emission; returns empty string if nothing emitted |
| `cleanModelOutput` | `fun cleanModelOutput(raw: String): String` | Strips chain-of-thought blocks (`<think>...</think>`, `<thought>...</thought>`) from any model family; safe on partial streaming buffers |

#### 2.1.4 `LocalHttpBackend` — OpenAI-Compatible HTTP Implementation

* **File:** `ai/LocalHttpBackend.kt`
* **Traces To:** [`POD-REQ-09`](./evidence-map.okf.md#2-requirements) ([`POD-ADR-007`](./evidence-map.okf.md#3-decisions))

**Outbound HTTP calls made by this class:**

| Call | Method | URL Pattern | Auth | Redirects | Timeout | Purpose |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| Chat completion | `POST` | `{baseUrl}/v1/chat/completions` | `Authorization: Bearer {key}` (when policy allows) | **Refused** | connect 10 s, read 180 s | Streaming or non-streaming inference |
| Model list probe (Ollama) | `GET` | `{baseUrl}/api/tags` | `Authorization: Bearer {key}` (when policy allows) | **Refused** | connect 4 s, read 6 s | Discover available models from Ollama |
| Model list probe (OpenAI) | `GET` | `{baseUrl}/v1/models` | `Authorization: Bearer {key}` (when policy allows) | **Refused** | connect 4 s, read 6 s | Fallback model discovery for OpenAI-compatible servers |

**Request payload (chat completion):**
```json
{
  "model": "string (chosen model name)",
  "messages": [
    { "role": "system", "content": "string (optional)" },
    { "role": "user", "content": "string" }
  ],
  "temperature": "double (default 0.3)",
  "stream": true,
  "max_tokens": "integer (optional)"
}
```

**Response handling:**
- If `Content-Type` contains `text/event-stream`: reads SSE lines via `SseReader`, emits cumulative cleaned text, detects `[DONE]` or `finish_reason` to stop.
- Otherwise: parses the full JSON body as a non-streaming OpenAI response (`choices[0].message.content`).
- If the server stops before the answer is finished (no `[DONE]` and no `finish_reason`), throws `IOException`.

**Pinning:** `pinned()` returns a new `LocalHttpBackend` with a fixed settings snapshot, so every part of one AI job goes to the same server ([`POD-ADR-007`](./evidence-map.okf.md#3-decisions)).

---

### <a id="server-policy"></a>2.2 `ServerPolicy` — Outbound Traffic Rules

* **File:** `ai/ServerPolicy.kt`
* **Traces To:** [`POD-REQ-09`](./evidence-map.okf.md#2-requirements) ([`POD-ADR-007`](./evidence-map.okf.md#3-decisions))

| Rule | Condition | Effect |
| :--- | :--- | :--- |
| HTTPS allowed | `scheme == "https"` | Any host permitted |
| HTTP loopback only | `scheme == "http"` and host is loopback | Permitted |
| HTTP home network only | `scheme == "http"` and host is private/link-local/`.local`/`.home.arpa` | Permitted |
| HTTP remote blocked | `scheme == "http"` and host is neither loopback nor home network | `ServerBlocked(NEEDS_HTTPS)` |
| Key origin mismatch | `keyOrigin != allowed.origin.toString()` | `ServerBlocked(KEY_OTHER_ADDRESS)` |
| Key over HTTP to non-loopback | `scheme == "http"` and not loopback | `ServerBlocked(KEY_NEEDS_HTTPS)` |
| Key with no origin | `keyOrigin.isBlank()` | `ServerBlocked(KEY_REENTER)` |

**Home network detection (`isHomeNetwork`):**
- `.local` or `.home.arpa` hostname suffix
- IPv4: `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `169.254.0.0/16`
- IPv6: link-local (`fe80::/10`) or unique-local (`fc00::/7`)

---

### <a id="ai-report"></a>2.3 `AiReports` — Report Delivery

* **File:** `ai/AiReport.kt`
* **Traces To:** [`POD-REQ-11`](./evidence-map.okf.md#2-requirements)

**Outbound HTTP call:**

| Call | Method | URL | Auth | Redirects | Timeout | Purpose |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| Report submission | `POST` | `BuildConfig.AI_REPORT_URL` | None (header-based idempotency) | **Refused** | call 30 s | Deliver an AI report to the configured receiver |

**Request payload:**
```json
{
  "kind": "string",
  "reason": "OFFENSIVE | HARMFUL | SEXUAL | INACCURATE | OTHER",
  "note": "string (max 1000 chars)",
  "output": "string (max 4000 chars)",
  "model": "string",
  "appVersion": "string"
}
```

**Headers:**
- `Accept: application/json`
- `Idempotency-Key: {id}` — stable across retries of one report

**Endpoint validation (`isValidEndpoint`):**
- `https://` with a non-blank host: always valid
- `http://` with a loopback host: valid only in debug builds
- User info, fragment: rejected

**Error taxonomy:**

| Exception | Trigger | User Message |
| :--- | :--- | :--- |
| `ReportNotAccepted(code)` | Receiver answered non-2xx | "The report service did not accept it (HTTP {code}). Try again later." |
| `InterruptedIOException` | Timeout | "The report service didn't answer in time. Try again." |
| `IOException` | Network failure | "The report was not sent. Check your connection and try again." |
| Other | Unknown | "The report was not sent. Try again." |

---

### <a id="net"></a>2.4 `Net` — Podcast Feed, Directory, and Model Downloads

* **File:** `feed/Net.kt`
* **Traces To:** [`POD-REQ-01`](./evidence-map.okf.md#2-requirements), [`POD-REQ-07`](./evidence-map.okf.md#2-requirements), [`POD-REQ-08`](./evidence-map.okf.md#2-requirements)

**Outbound HTTP calls:**

| Call | Method | URL Pattern | Auth | Redirects | Timeout | Purpose |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| Fetch feed / text | `GET` | Any user-supplied feed or text URL | None | Followed | connect 20 s, read 60 s | Retrieve podcast RSS/XML or transcript text |
| iTunes Search | `GET` | `https://itunes.apple.com/search?media=podcast&entity=podcast&limit={n}&term={q}` | None | Followed | connect 20 s, read 60 s | Directory search |
| iTunes Lookup | `GET` | `https://itunes.apple.com/lookup?id={id}&entity=podcast` | None | Followed | connect 20 s, read 60 s | Resolve a show by ID |
| Model / file download | `GET` | Any model or file URL | `Authorization: Bearer {token}` (HTTPS only, via `bearerHeader`) | Followed | connect 20 s, read 60 s | Download model files with resume and SHA-256 verification |

**Size limits:**

| Context | Limit |
| :--- | :--- |
| Feed text (`MAX_FEED_BYTES`) | 24 MB |
| Other text (`MAX_TEXT_BYTES`) | 8 MB |

**Download protocol:**
1. Writes to a `.part` file.
2. If `resume == true` and a `.part` file exists, sends `Range: bytes={existingBytes}-`.
3. On HTTP 416 (range not satisfiable), deletes the partial file and retries from scratch.
4. On HTTP 4xx (except 408, 429), throws `DownloadRejected`.
5. After all bytes arrive, if `expectedSha256` is set, verifies the checksum; deletes the file on mismatch.
6. Renames `.part` to the final destination.

**Bearer token rule (`bearerHeader`):** The token is sent only when the URL starts with `https://`. OkHttp also drops it on cross-host or scheme-downgrade redirects.

---

## 3. Asynchronous Event Contracts

Not recorded. The app publishes no domain events to an external broker.

---

## 4. Contract Interaction Sequence

```mermaid
sequenceDiagram
    autonumber
    participant Feature as App Feature (Summarizer / Ask)
    participant Backend as LlmBackend (interface)
    participant Policy as ServerPolicy
    participant HTTP as LocalHttpBackend (OkHttp)
    participant Server as Local / LAN Server

    Feature->>Backend: streamComplete(CompletionRequest)
    Backend->>Policy: target(baseUrl, apiKey, keyOrigin)
    alt Policy blocks
        Policy-->>Backend: ServerBlocked(reason)
        Backend-->>Feature: IOException (safe message)
    else Policy allows
        Policy-->>Backend: ServerTarget(baseUrl, apiKey?)
        Backend->>HTTP: POST {baseUrl}/v1/chat/completions
        Note over HTTP: Redirects refused.<br/>Bearer header only if policy allows.
        HTTP->>Server: HTTP request
        alt Server responds SSE
            Server-->>HTTP: text/event-stream chunks
            HTTP-->>Backend: Flow of cumulative cleaned text
            Backend-->>Feature: Flow<String>
        else Server responds JSON
            Server-->>HTTP: application/json (full response)
            HTTP-->>Backend: single emission
            Backend-->>Feature: Flow<String> (one value)
        else Server error
            Server-->>HTTP: HTTP 4xx/5xx
            HTTP-->>Backend: IOException with status
            Backend-->>Feature: IOException
        end
    end
```
