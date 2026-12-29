---
type: product-spec
title: "Recall Pods — Product Spec"
description: "Problem, listeners, requirements and testable acceptance criteria for Recall Pods 0.1.3."
resource: "../app/src/main/java/app/recall/pods/"
tags:
  - product-spec
  - podcasts
aidlc:
  module_code: "POD"
  phase: "discovery"
  status: "active"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "./evidence-map.okf.md"
    description: "Code, test and commit evidence"
  - resource: "./history/UX_PLAN.md"
    description: "Original UX tickets"
---

# Recall Pods — Product Spec

Reconstructed on 2026-12-24 from version 0.1.3. [Evidence for each requirement](./evidence-map.okf.md#2-requirements).

## 1. Why

**Problem.** Podcast downloads pile up on a phone, and it is hard to find where you heard something. AI can
help with the second problem, but it usually means sending listening data to someone's cloud.

**Value.** For people who listen on Android, Recall Pods keeps the newest episodes, cleans up the old ones, and
summarizes or answers questions from episode text. The AI runs on the phone or on a server the listener chooses.
There is no account and no AI service run by the developer.

### Outcomes

The app has no usage analytics, so outcomes are checked by tests and observation, not by tracking people.

| ID | Outcome | How it is checked | State |
| :--- | :--- | :--- | :--- |
| <a id="kpi-01"></a>`POD-KPI-01` | Storage follows the listener's rules and never loses a protected episode | Retention tests | Passing |
| <a id="kpi-02"></a>`POD-KPI-02` | Text and keys reach only the chosen AI backend | Fake-server tests | Passing |
| <a id="kpi-03"></a>`POD-KPI-03` | Closed testers use the app for 14 days without a crash that blocks them | Play Console and tester reports | Not started |

## 2. Who it is for

| ID | Person | Needs |
| :--- | :--- | :--- |
| <a id="per-01"></a>`POD-PER-01` | Listener | Fresh episodes offline, little upkeep, a way back to something they heard |
| <a id="per-02"></a>`POD-PER-02` | Self-hoster | To use a model on their own computer from the phone, without leaking keys |

**Not for now:** iOS, syncing between devices, cloud libraries, social features.

## 3. Main journey

```mermaid
flowchart LR
    Add["Find a show<br/>name, link or description"] --> Follow["Follow it and choose<br/>how many episodes"]
    Follow --> Down["Newest unplayed episodes<br/>download on an allowed network"]
    Down --> Listen["Play in the background"]
    Listen --> Clean["Played or older audio<br/>is cleaned up"]
    Down --> Sum["Summarize"]
    Down --> Ask["Ask a question"]
    Ask --> Source["Open the source<br/>at its timestamp"]
    Source --> Listen
```

## 4. Requirements

### <a id="req-01"></a>`POD-REQ-01`: Follow shows and keep the latest episodes on the phone
- <a id="ac-01-1"></a>**`POD-AC-01.1`** GIVEN a show set to the newest N, WHEN its feed is refreshed, THEN unplayed episodes among the newest N download, newest first. Played episodes and episodes removed earlier don't.
- <a id="ac-01-2"></a>**`POD-AC-01.2`** GIVEN "All episodes", WHEN the feed is refreshed, THEN the whole available archive qualifies and there is no newest-N cutoff.
- <a id="ac-01-3"></a>**`POD-AC-01.3`** GIVEN a known episode whose host moved its audio, WHEN the feed is refreshed, THEN the new link is used and the download, position and played state stay.

### <a id="req-02"></a>`POD-REQ-02`: Clean up storage without touching protected or loaded episodes
- <a id="ac-02-1"></a>**`POD-AC-02.1`** GIVEN cleanup is on for a show, WHEN a played episode's waiting time has passed or an episode falls outside the newest N, THEN its audio is deleted. Its history, text and summary stay.
- <a id="ac-02-2"></a>**`POD-AC-02.2`** GIVEN a protected episode or the one loaded in the player, WHEN any automatic cleanup runs, THEN its audio stays.
- <a id="ac-02-3"></a>**`POD-AC-02.3`** GIVEN a manual cleanup preview, WHEN the listener approves it, THEN only files in that preview that haven't changed since are deleted.

### <a id="req-03"></a>`POD-REQ-03`: Play in the background and resume in the right place
- <a id="ac-03-1"></a>**`POD-AC-03.1`** GIVEN an episode is playing, WHEN the app goes to the background, THEN audio continues with system media controls.
- <a id="ac-03-2"></a>**`POD-AC-03.2`** GIVEN audio longer than the feed says, WHEN playback stops, THEN the position is saved against the real length. A finished episode starts from the beginning.
- <a id="ac-03-3"></a>**`POD-AC-03.3`** GIVEN another app controls the media session, WHEN it tries to load audio, THEN that is refused. Play, pause and seek still work.
- <a id="ac-03-4"></a>**`POD-AC-03.4`** GIVEN an episode is loaded in the episode player or wide mini-player, WHEN transport controls (`−15s`, Play/Pause, `+30s`) are displayed, THEN the episode player separates the progress slider and elapsed/total time from a centered transport row with wide spacing (`>= 24dp`) and distinct touch targets (`>= 52dp` skip, `>= 56dp` play), and the wide mini-player separates skip buttons from Play/Pause (`>= 8dp`).

### <a id="req-04"></a>`POD-REQ-04`: Summarize an episode without losing the saved summary
- <a id="ac-04-1"></a>**`POD-AC-04.1`** GIVEN a transcript, or show notes when there is none, WHEN the listener asks for a summary, THEN it is written from that text and saved once, after the model finishes.
- <a id="ac-04-2"></a>**`POD-AC-04.2`** GIVEN a saved summary, WHEN a rewrite fails, stops early or returns nothing, THEN the saved summary stays.
- <a id="ac-04-3"></a>**`POD-AC-04.3`** GIVEN text longer than the model can read, WHEN it is summarized, THEN at most six parts spread across it are used, and every prompt fits the estimated budget.

### <a id="req-05"></a>`POD-REQ-05`: Answer questions from episodes on the phone, with sources
- <a id="ac-05-1"></a>**`POD-AC-05.1`** GIVEN matching text, WHEN the listener asks, THEN up to five excerpts are shown as sources, and their numbers match the numbers sent to the model.
- <a id="ac-05-2"></a>**`POD-AC-05.2`** GIVEN no matching text, WHEN the listener asks, THEN the app says it found nothing and doesn't call a model.
- <a id="ac-05-3"></a>**`POD-AC-05.3`** GIVEN an answer that quotes a show, WHEN that show is unfollowed, THEN the answer is removed.

Each question stands alone. The app doesn't check that the answer agrees with its sources, so it shows them.

### <a id="req-06"></a>`POD-REQ-06`: Let the listener choose where AI runs
- <a id="ac-06-1"></a>**`POD-AC-06.1`** GIVEN Gemini Nano is ready and no model has been chosen, saved or started downloading, WHEN the app opens, THEN it starts with Gemini Nano.
- <a id="ac-06-2"></a>**`POD-AC-06.2`** GIVEN a working model, WHEN another finishes downloading, THEN the working one stays selected.
- <a id="ac-06-3"></a>**`POD-AC-06.3`** GIVEN a phone that is short on memory or can't run a model, WHEN models are listed, THEN that row says so.

### <a id="req-07"></a>`POD-REQ-07`: Download models that resume and are checked before use
- <a id="ac-07-1"></a>**`POD-AC-07.1`** GIVEN an interrupted download, WHEN it runs again, THEN it asks the server for the remaining bytes.
- <a id="ac-07-2"></a>**`POD-AC-07.2`** GIVEN a finished download, WHEN its SHA-256 doesn't match, THEN it is deleted and never becomes a usable model.
- <a id="ac-07-3"></a>**`POD-AC-07.3`** GIVEN a file the listener imported, WHEN it has the same name as a built-in model, THEN it is usable but not treated as checked.

### <a id="req-08"></a>`POD-REQ-08`: Honor the download network setting for the whole transfer
- <a id="ac-08-1"></a>**`POD-AC-08.1`** GIVEN "Unmetered Wi-Fi only", WHEN the connection is mobile, metered, Ethernet or unknown, THEN episodes, transcripts and models wait.
- <a id="ac-08-2"></a>**`POD-AC-08.2`** GIVEN a transfer is running, WHEN the network or setting stops allowing it, THEN it stops at the next check, about once a second while bytes arrive, and counts as waiting instead of failed.
- <a id="ac-08-3"></a>**`POD-AC-08.3`** GIVEN "Any network" on a data plan, WHEN a model download is tapped, THEN the app shows the size and asks first.

Streaming, search, feed checks and artwork aren't covered by the setting. Android manages Gemini Nano itself.

### <a id="req-09"></a>`POD-REQ-09`: Send keys and episode text only to the server the listener chose
- <a id="ac-09-1"></a>**`POD-AC-09.1`** GIVEN a key saved for server A, WHEN the address changes to server B, THEN B never receives it.
- <a id="ac-09-2"></a>**`POD-AC-09.2`** GIVEN a server outside the phone and home network, WHEN its address uses `http://`, THEN nothing is sent.
- <a id="ac-09-3"></a>**`POD-AC-09.3`** GIVEN an AI job in progress, WHEN the AI settings change, THEN the job stops instead of moving to the new backend.

### <a id="req-10"></a>`POD-REQ-10`: Keep private data out of logs; share them only after review
- <a id="ac-10-1"></a>**`POD-AC-10.1`** GIVEN a failure involving a private link or title, WHEN it is logged, THEN only the time, component, event code, error class, status and app stack frames are written.
- <a id="ac-10-2"></a>**`POD-AC-10.2`** GIVEN a log report, WHEN the listener opens it, THEN the text shown is the text that is copied or put in the email draft. Nothing is sent automatically.

### <a id="req-11"></a>`POD-REQ-11`: Report an AI response from inside the app
- <a id="ac-11-1"></a>**`POD-AC-11.1`** GIVEN a report, WHEN it is sent, THEN it has exactly six fields and never includes the listener's question as a field.
- <a id="ac-11-2"></a>**`POD-AC-11.2`** GIVEN a failed send, WHEN it is retried, THEN it keeps the same report id. Only a 2xx answer counts as delivered.

### <a id="req-12"></a>`POD-REQ-12`: Remove a show easily with playback safety
- <a id="ac-12-1"></a>**`POD-AC-12.1`** GIVEN the listener is on the `Shows` grid or a show page, WHEN they open the card menu (`⋮`) or tap **Remove show**, THEN the same confirmation dialog opens without leaving the collection.
- <a id="ac-12-2"></a>**`POD-AC-12.2`** GIVEN an episode of that show is loaded in the player, WHEN removal is requested, THEN removal is blocked until playback stops, and removing the show still removes any answer citing it (`POD-AC-05.3`).

### <a id="req-13"></a>`POD-REQ-13`: Pick specific or more episodes after following a show
- <a id="ac-13-1"></a>**`POD-AC-13.1`** GIVEN a followed show, WHEN the listener opens **Pick episodes**, THEN they can filter known episodes by title, check specific undownloaded episodes, or tap **+3 more** / **+5 more** without changing the show's automatic download rule.
- <a id="ac-13-2"></a>**`POD-AC-13.2`** GIVEN picked episodes (including older, played, or previously removed episodes), WHEN the listener confirms download, THEN downloads run through `DownloadGate`, finished picks are marked protected so automatic cleanup keeps them, and their text is indexed for summaries and Ask.

## 5. Rules that always hold

- <a id="inv-biz-01"></a>**`POD-INV-BIZ-01`** Protected audio and the loaded episode are never deleted automatically.
- <a id="inv-biz-02"></a>**`POD-INV-BIZ-02`** A show or episode id is never given to a different show or episode.
- <a id="inv-biz-03"></a>**`POD-INV-BIZ-03`** Nothing goes to the developer unless the listener chooses to send it.
