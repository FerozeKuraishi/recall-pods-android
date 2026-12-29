---
type: live-ops
title: "Recall Pods for iOS — Build and release operations"
description: "Host setup, CI commands, device evidence, privacy review and recovery for iPhone builds."
resource: "./index.md"
tags:
  - ios
  - live-ops
aidlc:
  module_code: "IOS"
  phase: "release"
  status: "proposed"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../../.github/workflows/ci.yml"
    description: "Existing CI"
  - resource: "./build-plan.okf.md"
    description: "Gates"
  - resource: "./test-spec.okf.md"
    description: "Verification matrix"
---

# Build, test and release operations

**Mostly proposed.** The Swift rules build today with [the container command in ADR-007](./decisions/adr-007-build-without-a-mac.okf.md#decision). [CI](../../.github/workflows/ci.yml) has the working Mac commands for `ios/RecallPods.xcodeproj`. A [signing job](../../.github/workflows/ios-release.yml) exists but is off and has never run ([setup steps](./release/signing-setup.okf.md)).
Keep [the existing Android checks](./module-context.okf.md#checks-available-today) throughout the work.

## <a id="build"></a>Host setup and build matrix

| Host | Needs | Checks |
| --- | --- | --- |
| Windows or Linux | Git, Node, JDK 17, Android SDK 37, Gradle wrapper | Existing CI, common JVM tests and contract checks. No Apple signing material |
| Local generation host | Approved local Qwen 4 tag and digest, Ollama, Python, isolated workspace | [Runner preflight](./aidlc-workflow.okf.md#runner) and small reviewed patches only |
| Apple silicon Mac | Compatible macOS, Xcode and simulator runtimes, command-line tools, JDK 17, Gradle, Android SDK if Gradle configures `:app` | Apple framework tests, Swift unit and UI checks, device build and archive |
| Physical iPhone | Approved development signing and generated content | Actual audio sessions, network changes, locking, interruptions, low space, memory and accessibility |

Check [Xcode requirements](https://developer.apple.com/xcode/system-requirements) and [KMP compatibility](./decisions/adr-001-shared-rules.okf.md) together.
Pin known-working versions in source and CI after 03. Confirm the oldest supported OS and a current OS. Use the minimum supported hardware class and a recent phone.
Do not make a paid cloud build account or local inference a requirement for ordinary compilation.

### Proposed commands after 03

From the repository root, inspect generated tasks first. Match names to the selected targets and shared scheme.
These commands have **not** been run for iOS. Use a fresh results directory for each job.

```sh
node scripts/validate_okf.mjs --root specs
git diff --check
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --console=plain
./gradlew :shared:tasks --all
./gradlew :shared:jvmTest --console=plain
```

On Mac use [Xcode's command-line tools](https://developer.apple.com/documentation/xcode/xcode-command-line-tool-reference).
Select the intended Xcode installation and set `SIMULATOR_UDID` from an available destination.

```sh
xcodebuild -version
xcrun simctl list devices available
./gradlew :shared:iosSimulatorArm64Test :shared:linkReleaseFrameworkIosArm64 --console=plain
xcodebuild -project ios/RecallPods.xcodeproj -scheme RecallPods -showdestinations
xcodebuild test -project ios/RecallPods.xcodeproj -scheme RecallPods \
  -destination "platform=iOS Simulator,id=${SIMULATOR_UDID}" \
  -resultBundlePath build/RecallPods.xcresult
```

Run common fixtures through the Swift wrapper and Android caller in addition to library tests.
If Gate 01 selects native Swift, remove shared Gradle jobs and require the same corpus on both native clients.
Record the clean checkout commands in CI and keep them executable locally. No signing secrets in pull-request jobs.
Run Linux and Mac on changes to contracts, build logic or common code. Require the affected app's checks for platform-only changes.
Before distribution run both complete suites, compare minified Android behavior and test the archived iOS build.
Treat build reports, simulator recordings and result bundles as private until reviewed.

## <a id="release"></a>Distribution checklist

- [ ] Establish the owner-controlled [Apple developer account and team](https://developer.apple.com/help/account/basics/about-your-developer-account), unique bundle identifier, build numbers, signing identities and provisioning. Keep keys and profiles out of Git, test fixtures and model prompts. Separate debug and release identities.
- [ ] Review audio background mode, actual scheduled task identifiers and local network purpose string against shipped functionality. Exclude fixture routes, test trust exceptions, unsupported providers, debug switches and secrets from Release.
- [ ] Test fresh install and upgrade from the preceding beta with protected media, an interrupted transfer and a saved summary. Repeat [the matrix](./test-spec.okf.md) on named simulators and physical hardware. Exercise a developer-signed equivalent on device before TestFlight and the distributed build during beta.
- [ ] Inventory every destination and third-party SDK in the archive. Reconcile bundled and public iOS privacy wording, [App Privacy responses](https://developer.apple.com/app-store/app-privacy-details/), [privacy manifests](https://developer.apple.com/documentation/bundleresources/privacy-manifest-files), required-reason APIs and [applicable SDK signatures](https://developer.apple.com/support/third-party-SDK-requirements/). Android policy text needs an iOS-specific review.
- [ ] Recheck [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/) for background modes, downloadable code and data (2.5), explicit sharing permission including third-party AI (5.1), and rights to directory, streaming and downloadable content (5.2). Document authorizations and model licenses. These checks do not guarantee approval.
- [ ] Verify listing, screenshots with made-up content, support and privacy links, age rating, export compliance responses, release notes, review instructions and demonstration without a private server. Recheck SDK submission rules at release time.
- [ ] Produce and validate an owner-authorized Release archive. Retain its identifier, commit, dependency versions, checksums, dSYMs and reviewed results outside source control. Owner approves the specific upload at [Gate 03](./build-plan.okf.md#gate-03).
- [ ] Use [TestFlight](https://developer.apple.com/testflight/) for approved testers. Review opt-in reports and beta feedback, reproduce blockers on synthetic data, retest fixes and document unresolved gaps. Require [Gate 04](./build-plan.okf.md#gate-04) separately before App Store submission.

## Incident response

| Symptom | Immediate response | Recovery proof |
| --- | --- | --- |
| Bad migration or unexpected cleanup | Pause distribution, preserve affected data, disable the failing mutation in the fix and reproduce with a scratch library | Upgrade from the affected schema without dropping rows or trusting stale paths |
| Data sent to a wrong destination | Halt affected rollout, disable the adapter in the next build, review exposure and credential revocation with the owner | Two-server negative tests and a new consent review before re-enabling |
| Crash on startup | Recover with optional AI disabled and original library unopened until migration is safe | Cold start, interrupted initialization and repeated launch on affected device class |
| Transfer appears stuck | Inspect safe state codes, settings, storage and task expiry. Keep valid partials | Relaunch and complete exactly once on a permitted path |

Use reviewed local event codes and owner-approved tester feedback. No automatic upload, remote kill switch or analytics is assumed.
Stop further beta distribution or pause a phased rollout where available. For installed builds ship a higher build with a forward-compatible fix.
Reverting a Git commit cannot roll back a database on a listener's phone.
