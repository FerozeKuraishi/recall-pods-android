---
type: decision
title: "Recall Pods for iOS — IOS-ADR-007 · Rules build anywhere, Apple builds run in CI"
description: "Keep the rules in a plain Swift package tested on Linux, and use hosted Mac runners until a Mac is available."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "accepted"
  decision_id: "IOS-ADR-007"
  date: "2026-12-26"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-26T16:00:00Z"
sources:
  - resource: "../live-ops.okf.md"
    description: "Build hosts"
  - resource: "../../../.github/workflows/ci.yml"
    description: "Current CI"
---

# IOS-ADR-007 · Rules build anywhere, Apple builds run in CI

**Accepted** on 26 December 2026. The plan assumed a Mac on hand. Development happens on a Windows PC, and no Mac has been confirmed.

## Decision

1. Put the rules in a Swift package, `ios/RecallRules/`, that imports nothing from Apple. The app will depend on it as a local package.
2. Test the package on Windows or Linux in the pinned `swift:6.4.4-noble` container. This is the everyday loop for Qwen 4 tickets.
3. Build the app and run Simulator tests on GitHub's hosted Mac runners. [They are free for public repositories](https://docs.github.com/en/actions/reference/runners/github-hosted-runners), and this one is public.
4. Pin the Xcode version when the app shell lands. [Apple requires Xcode 26 or later](https://developer.apple.com/news/upcoming-requirements/) for uploads as of this date.

```sh
docker run --rm -v "$PWD:/repo" -w /repo/ios/RecallRules swift:6.4.4-noble \
  swift test --scratch-path /tmp/build
```

## Limits

- Linux proves the rules, not the app. SwiftUI, AVPlayer, Keychain and URLSession behavior need a Mac runner, and audio, locking and network changes need a real iPhone.
- Hosted Macs can be busy. On 26 December 2026 GitHub twice cancelled a `macos-26` job after 15 minutes without a machine. Simulator tests now use `macos-15` with Xcode 26.3, the device build uses `macos-26` with Xcode 26.6, and a pull request needs two Macs instead of three. A Mac can also start before its Simulator lists any iPhones, so CI waits for the phone and starts it before testing.
- Debugging through CI is slow. **A Mac and an iPhone are still needed before [IOS-WU-07](../build-plan.okf.md#wu-07) can pass Gate 02**, and signing needs an Apple developer account.
- If the repository becomes private, Mac minutes are billed. The commands stay runnable on any Mac, so CI remains replaceable.
- Foundation differs slightly between Linux and Apple. Use it only in tests, or where both hosts run the same cases.
