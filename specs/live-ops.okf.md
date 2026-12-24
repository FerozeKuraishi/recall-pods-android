---
type: live-ops
title: "Recall Pods — Live Operations"
description: "How to release the app, what can be observed after release, and what to do when something breaks."
resource: "../app/src/main/java/app/recall/pods/"
tags:
  - live-ops
  - release
aidlc:
  module_code: "POD"
  phase: "live"
  status: "draft"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "./product-spec.okf.md"
    description: "Requirements"
  - resource: "./test-spec.okf.md"
    description: "Checks"
  - resource: "../store-listing/PLAY_CONSOLE_GUIDE.md"
    description: "Listing and policy answers"
---

# Recall Pods — Live Operations

**State on 2026-12-24:** draft app in Play Console, production inactive. Nothing here has been used for a public release.

## 1. Path to production

```mermaid
flowchart LR
    build["Signed bundle<br/>release checks"] --> internal["Internal testing"]
    internal --> closed["Closed testing<br/>12 testers, 14 days"]
    closed --> apply["Apply for production"]
    apply --> prod["Production"]
    style prod stroke-dasharray: 5 5
```

The 12 testers and 14 days are Google's rule for new personal accounts, as recorded in the
[Play Console guide](../store-listing/PLAY_CONSOLE_GUIDE.md).

## 2. Release checklist

1. Raise `versionCode` and `versionName`.
2. Set `RECALL_STORE_FILE`, `RECALL_STORE_PASSWORD` and `RECALL_REPORT_URL` outside the repository. The build stops without a valid report address.
3. Run `./gradlew :app:testDebugUnitTest :app:lintRelease :app:bundleRelease`.
4. Check signing, 16 KB alignment, a clean install, an upgrade, and background playback.
5. Match the [privacy policy](../docs/legal/privacy-policy.md) and Data safety answers to the build.
6. Record the commit, bundle hash and results. The owner uploads it and tags the commit.

## 3. What can be observed

| Signal | Source | Limit |
| :--- | :--- | :--- |
| Crashes and freezes | Play Console vitals | Only from people who share diagnostics with Google |
| What failed on one phone | Log the listener emails after reviewing it | 32 KiB of event codes, no private text |
| Bad AI answers | In-app reports, read with [`npm run reports`](../report-service/README.md) | Kept 90 days, 500 new ones a day. Anyone can send a false one |
| Usage, retention, answer quality | — | Not collected, by design |

## 4. Runbooks

### <a id="runbook-01"></a>`POD-RUNBOOK-01`: A model closes the app
1. Reopen the app. The crash guard skips that accelerator, or that file if it was running on the CPU.
2. Choose another model or a model server. Core playback doesn't need AI.
3. Ask for the log. Look for `last-crash` and the device line.
4. If one accelerator fails on many phones, change the order in `CrashGuard.candidateOrder` and release an update.

### <a id="runbook-02"></a>`POD-RUNBOOK-02`: A model download fails for everyone
1. "Refused" with 404 or 410 means the pinned file is gone. "Damaged" means the checksum didn't match.
2. Don't remove the checksum. Find the published revision, then change its link, size and SHA-256 together.
3. Run `AiUtilsTest` and `GraniteCatalogTest`, download the real file once, then release.

### <a id="runbook-03"></a>`POD-RUNBOOK-03`: A bad release
1. Halt the rollout in Play Console. An installed version can't be pulled back.
2. Fix forward with a higher `versionCode`. An older app can't open a newer database, so never ship a lower schema version.

### <a id="runbook-04"></a>`POD-RUNBOOK-04`: Private data in a log
1. Stop the release. Reproduce it with marker words and add them to `DownloadAndLogsTest`.
2. Fix the caller, then raise `log_format` so old logs are deleted on the next start.
