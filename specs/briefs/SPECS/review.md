# Review of the spec drafts

`qwen4:35b-a3b` wrote a first draft of each spec on 2026-12-24 with
[`scripts/qwen/draft_specs.mjs`](../../../scripts/qwen/draft_specs.mjs). It was given the evidence map, the OKF template
and the source files for each document. The raw drafts are one commit, *"Draft the specs with qwen4:35b-a3b"*, so the
next commit shows every change. Claude Opus 5.6 checked them against the code and rewrote them.

## Errors that were fixed

| Draft | Said | The code says |
| :--- | :--- | :--- |
| Product spec | Cleanup removes the episode record | Only the audio goes. History, text and summary stay |
| Product spec | Follow-up questions keep the earlier context | Each question stands alone. The name `FollowUpTest` was misread |
| Product spec | The checksum is checked on every model start | It's checked once after the download. A marker records the result |
| Product spec | Claims about competing apps | No source, so removed |
| Solution design | Storage uses Room | It uses `SQLiteOpenHelper` directly |
| Solution design | `diag` has no dependencies, and `data` must not use `play` | Both imports exist. They are the loops in [`POD-TD-01`](../../tech-debt.okf.md#td-01) |
| Solution design | The network is rechecked for each chunk | About once a second while bytes arrive |
| Solution design | The context diagram left out Apple's podcast directory | Search sends the listener's words there |
| Build plan | Listed L2, L3, L4, G1, G2 and G4 commits under the earlier follow-ups, and N2 and N3 commits under L1 and N1 | Units now match the pull requests |
| Test spec | `KaiFindingsTest` checks that files survive cleanup | It checks which app may load audio, and bad dates |
| Test spec | Every test is `pending` | All 234 passed |
| Live operations | There are no database migrations | The schema is at version 4, with three upgrades |
| Live operations | Play Console can roll back to an earlier version | Play only halts a rollout. A fix needs a new version code |
| ADR-001 | Decided on 2026-11-15 after weighing three options | The date and the options were invented. Neither was recorded |
| ADR-002 to ADR-008 | Decided on 2026-12-24 | That is the day they were written down. The commits are older |
| ADR-008 | Secrets are removed before they reach the disk | Scrubbing runs when a report is built. The log is safe because it takes only event codes |
| Data schema | Summaries and episode titles aren't sensitive | They show what someone listens to, so they never go in logs |

## What else changed

- Template rules that don't fit a phone app were removed, such as tenant ids and message brokers.
- The C3 diagram went from about 40 boxes to the nine packages, with their real imports.
- Links that followed the template's folders were corrected.
- `POD-ADR-009`, the [TDD plan](../../tdd-plan.okf.md) and the diagram board had no Qwen draft.

The interface contract and the data schema needed the fewest corrections.
