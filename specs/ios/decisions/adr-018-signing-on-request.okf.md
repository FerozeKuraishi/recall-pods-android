---
type: decision
title: "Recall Pods for iOS — IOS-ADR-018 · Signing only on request"
description: "A separate job on a hosted Mac signs a build when the owner approves that run. Uploading is a second, explicit choice."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "release"
  status: "proposed"
  decision_id: "IOS-ADR-018"
  date: "2026-12-29"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-29T12:00:00Z"
sources:
  - resource: "../build-plan.okf.md"
    description: "IOS-WU-11 and Gates 02 to 04"
  - resource: "../live-ops.okf.md"
    description: "Distribution checklist"
---

# IOS-ADR-018 · Signing only on request

**Proposed** on 29 December 2026 for [IOS-WU-11](../build-plan.okf.md#wu-11). The owner has not accepted it.

## Context

There is no Mac, so a hosted one has to sign. The repository is public, so anyone can open a pull request, and any signed-in GitHub user can download a run's files.

## Decision

1. **Signing has its own workflow, started by hand on `main`.** Pull requests and pushes can't start it.
2. **It is off by default.** It does nothing until the owner sets the repository variable `IOS_SIGNING` to `on`.
3. **The keys live in a protected GitHub environment** named `ios-release`, where the owner approves each run. They are never in the repository, in ordinary checks or in a prompt.
4. **We make the certificate and profile once, by hand.** Letting Xcode manage them needs a key with far wider rights over the account.
5. **Uploading is a separate choice for each run,** off by default. Only a build that [Gate 03](../build-plan.okf.md#gate-03) names may be uploaded.
6. **The run keeps no files.** It reports the commit, build number and checksum.

## Consequences

- The certificate and profile expire after a year and must be replaced by hand.
- Without a Mac, a build that isn't uploaded only proves that signing works.
- The job can't be tried before there is an Apple account. Until then only its rules are tested.
