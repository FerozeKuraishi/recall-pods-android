# Ticket briefs for the local model

These are the prompts given to `qwen4:35b-a3b` in Ollama. Each `brief*.md` was written before the
code for its ticket. Each `feedback*.md` or `review*.md` is a
review sent back after a round. The text is unedited. Briefs from 2026-12-23 were added to git a day later; A1 was committed before its code. Tickets are defined in [RELEASE_PLAN.md](../history/RELEASE_PLAN.md).

[`scripts/qwen/run_ticket.py`](../../scripts/qwen/run_ticket.py) sends a brief and the named source files to the
model (`--engine ollama` default, or `--engine basalt` for OpenAI-compatible SSE at `http://127.0.0.1:8091/v1/chat/completions` with `reasoning_effort: "none"`). It applies the answer only if every edit matches exactly one place.

| Ticket | Result | Files |
| :--- | :--- | :--- |
| L1 Private data out of logs | `c089f4f` | [brief](./L1/brief.md), [review 1](./L1/review1.md) |
| L2 One safe event per failure | `8c9be83` | [brief](./L2/brief.md), [feedback 1](./L2/feedback1.md), [feedback 2](./L2/feedback2.md) |
| L3 Review logs before sending | `01a5523` | [brief](./L3/brief.md), [feedback 1](./L3/feedback1.md) |
| L4 Reliable recovery | `df590ef` | [brief](./L4/brief.md), [feedback 1](./L4/feedback1.md) |
| N1 One network decision | `030614d` | [brief](./N1/brief.md) |
| N2 Enforce it during transfers | `003f246` | [brief](./N2/brief.md), [review 1](./N2/review1.md), [review 2](./N2/review2.md) |
| N3 Honest waiting states | `1d905ff` | [brief A](./N3/brief-a.md), [brief B](./N3/brief-b.md) |
| N4 One download job | `25bbfd3` | [brief](./N4/brief.md), [feedback 1](./N4/feedback1.md) |
| G1 Small-model prompt budget | `798e9ff` | [brief](./G1/brief.md), [feedback 1](./G1/feedback1.md), [PromptBudget brief](./G1/brief-pb.md), [test brief](./G1/brief-test.md) |
| G2 Granite 350M download | `2803db1` | [brief](./G2/brief.md), [edits brief](./G2/brief-edits.md), [test brief](./G2/brief-test.md) |
| G4 Keep the working model | `26ca6d8` | [brief](./G4/brief.md), [test brief](./G4/brief-test.md) |
| A1 One-way packages (`POD-WU-15`) | `2a24b64`, `359952b` | [test brief](./A1/brief-test.md), [brief](./A1/brief.md) |
| U1 Easy show removal (`POD-WU-25`, Basalt `qwen4`) | `05c129c`, `cdf1a39` | [test brief](./U1/brief-test.md), [brief](./U1/brief.md) |
| U2 Pick specific/more episodes (`POD-WU-26`, Basalt `qwen4`) | `5f82ed4`, `a085bd3` | [test brief](./U2/brief-test.md), [policy & sync](./U2/brief-policy-sync.md), [UI](./U2/brief-ui.md) |
| U3 Spacious player controls (`POD-WU-32`, Basalt `qwen4`) | `d77aa5f`, `e917613` | [test brief](./U3/brief-test.md), [brief](./U3/brief.md) |
| Spec drafts, 2026-12-24 | [specs/](../index.md) | [review](./SPECS/review.md) |

## Proposed iOS tickets

IOS-03A is done (`24d3636`). IOS-04C is done (`0037077`). IOS-04A and IOS-04B are **unrun drafts**. All follow the [iOS workflow](../ios/aidlc-workflow.okf.md). Verify the runner and toolchains before dispatch.

| Ticket | Test first | Implementation after red |
| --- | --- | --- |
| IOS-04C · Swift retention with shared cases | [Android test](./IOS-04C/brief-android.md), [feedback](./IOS-04C/feedback1.md), [Swift test](./IOS-04C/brief-test.md) | [Swift rule](./IOS-04C/brief.md), [feedback](./IOS-04C/feedback2.md) |
| IOS-03A · iPhone app shell | [App tests](./IOS-03A/brief-test.md) | [Five tabs](./IOS-03A/brief.md), [feedback](./IOS-03A/feedback1.md) |
| IOS-05A · Feed parser with shared cases | [Android test](./IOS-05A/brief-android.md), [Swift test](./IOS-05A/brief-test.md) | [Parser](./IOS-05A/brief.md) |
| IOS-05D · Follow, refresh and unfollow | [Model tests](./IOS-05D/brief-test.md) | [Model](./IOS-05D/brief.md), [feedback](./IOS-05D/feedback1.md) |
| IOS-05E · Screens for following | [App tests](./IOS-05E/brief-test.md) | [Screens](./IOS-05E/brief.md), [feedback](./IOS-05E/feedback1.md) |
| IOS-06A · Network rule for downloads | [Rule tests](./IOS-06A/brief-test.md) | [Rule](./IOS-06A/brief.md) |
| IOS-06D · Download queue | [Queue tests](./IOS-06D/brief-test.md) | [Queue](./IOS-06D/brief.md) |
| IOS-06E · Download screens | [Status and app tests](./IOS-06E/brief-test.md) | [Status and screens](./IOS-06E/brief.md) |
| IOS-07A · Playback rules | [Rule tests](./IOS-07A/brief-test.md) | [Rules](./IOS-07A/brief.md) |
| IOS-07D · Player screens | App tests by the reviewer | [Screens](./IOS-07D/brief.md) |
| IOS-07E · Cleanup screens | App tests by the reviewer | [Screens](./IOS-07E/brief.md) |
| IOS-08A · Transcripts and ranking | Shared cases by the reviewer | [Rules](./IOS-08A/brief.md) |
| IOS-08D · Search screen | App test by the reviewer | [Screen](./IOS-08D/brief.md) |
| IOS-08E · Find podcasts by name | Tests by the reviewer | [Directory](./IOS-08E/brief.md), [screen](./IOS-08E/brief-screen.md) |
| IOS-09A · Prompts and reply cleaning | Tests by the reviewer | [Brief](./IOS-09A/brief.md) |
| IOS-09E · Summary parts and prompts | Tests by the reviewer | [Brief](./IOS-09E/brief.md) |
| IOS-09F · Report text | Tests by the reviewer | [Brief](./IOS-09F/brief.md) |
| IOS-10A · Export file and address check | Tests by the reviewer | [Brief](./IOS-10A/brief.md) |
| IOS-04A · Move the Kotlin retention rules (deferred to IOS-WU-13) | [Android test](./IOS-04A/brief-test.md) | [Shared source](./IOS-04A/brief.md) |
| IOS-04B · Connect the Swift adapter (deferred to IOS-WU-13) | [XCTest](./IOS-04B/brief-test.md) | [Swift bridge](./IOS-04B/brief.md) |
