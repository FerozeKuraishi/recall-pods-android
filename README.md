# Recall Pods

[![CI](https://github.com/FerozeKuraishi/recall-pods-android/actions/workflows/ci.yml/badge.svg)](https://github.com/FerozeKuraishi/recall-pods-android/actions/workflows/ci.yml)

An Android podcast app that downloads the latest episodes of the shows you follow, deletes old ones by your rules,
and can summarize episodes or answer questions about them with sources. The AI runs on the phone
(Gemma, Granite or Android's Gemini Nano) or on a model server you run. There is no account and no AI service
run by the developer.

| Latest | Ask, with sources | Choose a model | Storage |
| :---: | :---: | :---: | :---: |
| ![Latest episodes](docs/screenshots/01-latest-light.png) | ![An answer with numbered sources](docs/screenshots/03-ask-cited-light.png) | ![List of AI models](docs/screenshots/05-models-dark.png) | ![Storage and download settings](docs/screenshots/06-storage-downloads-dark.png) |

*Emulator screenshots with made-up shows.*

**Status, December 2026:** version 0.1.3 is built and is a draft in Google Play Console. It isn't public yet.

## Architecture

```mermaid
flowchart LR
    subgraph Phone["On the phone"]
        ui["Compose UI"] --> play["Media3 playback"]
        ui --> work["WorkManager jobs"]
        ui --> ai["AI runtime"]
        play --> data[("SQLite and<br/>downloaded files")]
        work --> data
        ai --> data
        ai --> local["LiteRT-LM or<br/>Gemini Nano"]
    end
    work --> feeds["Podcast hosts"]
    work --> hf["Hugging Face<br/>checked model files"]
    ai -. "only if you choose it" .-> server["Your own<br/>model server"]
```

A few decisions worth reading:

- [A saved marker detects native crashes](specs/decisions/adr-002-crash-guard.okf.md), so a bad GPU driver closes the app at most once.
- [Each AI job stays on one backend](specs/decisions/adr-007-pinned-ai-jobs.okf.md), and an API key goes only to the server it was entered for.
- [Logs hold event codes](specs/decisions/adr-008-event-code-logs.okf.md), never titles, links or search words.
- [One network decision](specs/decisions/adr-005-download-gate.okf.md) is checked again during every offline download.

## Specs

| To see | Read |
| :--- | :--- |
| What the app must do | [Product spec](specs/product-spec.okf.md) |
| C4 diagrams and key flows | [Solution design](specs/solution-design.okf.md) |
| Why it's built this way | [Decision records](specs/index.md#decisions) |
| How features are tested, and proof the tests can fail | [TDD build plan](specs/tdd-plan.okf.md) |
| Code, tests and commits for each requirement | [Evidence map](specs/evidence-map.okf.md) |
| Everything else | [Spec index](specs/index.md) |

## How it was built

1. **Prototype, October 2026.** Working code first, with no written spec.
2. **Tickets, December 2026.** UX and release plans with pass conditions. From 23 December, each ticket got a written brief.
   A local model (`qwen4:35b-a3b` in Ollama) wrote the code. Claude reviewed, corrected, built and tested it. The owner merged every pull request.
3. **Specs, 24 December 2026.** Qwen drafted the documents in `specs/` from the code and history. Claude checked and rewrote them.
   They describe existing code after the fact. From `POD-WU-15` on, the spec and a failing test come before the code.

The [briefs and reviews](specs/briefs/README.md) are published as they were sent. The
[evidence map](specs/evidence-map.okf.md#4-who-wrote-what) says who wrote what, and lists the [known gaps](specs/evidence-map.okf.md#5-gaps).

## Repository

```text
app/            Android app. Kotlin sources in app/src/main/java/app/recall/pods/
specs/          Specs, decisions, briefs and original plans
docs/           Public site, privacy policy and screenshots
store-listing/  Play listing text and graphics
report-service/ Receives reports about AI text (Cloudflare Worker)
scripts/        Run, test fixtures, spec validator, local-model runner
AGENTS.md       Rules for people and coding agents working here
```

## What to expect from it

- **Episodes:** choose the newest *N* or all of them for each show. Protected episodes are never deleted automatically.
- **Summaries and answers** use the feed's transcript if there is one, otherwise the show notes. The app says which. It doesn't transcribe audio.
- **Answers can be wrong.** Search matches keywords and a small model writes the answer, so the sources are always shown.
- **Models** are 0.5 to 3.5 GB. Built-in downloads are checked against a pinned SHA-256.
- **Tested so far:** unit tests, an Android 16 emulator, and Gemini Nano on a Pixel 11 Pro. Answers from Gemma 4 and Granite on a phone haven't been checked.

What leaves the phone is in the [privacy policy](docs/legal/privacy-policy.md).

## Build and run

You need JDK 17 and Android SDK platform 37. Set `JAVA_HOME`, and put `sdk.dir` in `local.properties`.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On Windows, one script builds, tests, starts an emulator or uses an attached phone, and launches the app:

```powershell
./scripts/run-local.ps1 -SetupEmulator   # first time: installs the emulator image
./scripts/run-local.ps1                  # after that. Options: -Logcat, -ModelPath <file.litertlm>, -Serial <id>
```

To check the specs: `node scripts/validate_okf.mjs --root specs`

### Release build

```sh
./gradlew :app:testDebugUnitTest :app:lintRelease :app:bundleRelease   # app/build/outputs/bundle/release/app-release.aab
```

Set these in your user-level `~/.gradle/gradle.properties`, never in this repo:

| Property | |
| :--- | :--- |
| `RECALL_STORE_FILE` | Path to the upload keystore (key alias `upload`). Without it the bundle is unsigned |
| `RECALL_STORE_PASSWORD` | Password for the keystore and the key |
| `RECALL_REPORT_URL` | HTTPS address that receives reports about AI text. Release builds stop without a valid one. The service is in [report-service/](report-service/README.md) |
| `RECALL_SUPPORT_EMAIL` | Optional support address. Defaults to the one in the privacy policy |
| `RECALL_ALLOW_MISSING_REPORT_URL` | `true` allows a release build without a report address, for local testing only |

The app bundles the [privacy policy](docs/legal/privacy-policy.md), and the public copy comes from `main`, so one edit updates both.
Release steps and runbooks are in [live operations](specs/live-ops.okf.md).
