# Recall Pods

An Android podcast app that stays light: subscribe to shows, get the **latest
episodes** automatically, and let old ones **delete themselves**. The AI features
(find a show, summarize, search and ask) can run **on the phone** (Gemma 4 through
LiteRT-LM, or Android's built-in Gemini Nano), or on a model server you run yourself.
No account, and no AI service run by the developer. What leaves the phone is listed in the
[privacy policy](docs/legal/privacy-policy.md) and, in detail, in
[store-listing/PLAY_CONSOLE_GUIDE.md](store-listing/PLAY_CONSOLE_GUIDE.md).

It is the pocket companion to [Recall](../Podcasts/app), the desktop library. The phone
app starts empty and keeps only what you choose; the desktop keeps everything.

## What it does

| Tab | |
|---|---|
| **Latest** | What is on the phone, newest first. Play, keep, open details |
| **Shows** | Your subscriptions. Per show: choose any number of latest episodes or all episodes, auto-delete on/off, unsubscribe |
| **Add** | Find a show by name, an Apple Podcasts / website / RSS link, or a vague description |
| **Ask** | Questions answered from the episodes on the phone, with sources |

**Retention rules** (per show, in `policy/Retention.kt`, unit-tested):
- choose the newest *N* episodes (any positive count) or **All episodes**, when following a show or later under **Shows > show > Choose episodes**; saving starts downloads immediately
- unplayed episodes in the selection are downloaded, newest first; already played or removed episodes are skipped
- **All episodes** includes the archive available from the feed and future releases; it has no latest-episode cutoff, while played/age cleanup rules still apply (turn off automatic cleanup for the show under Storage to keep downloads)
- with auto-delete on, a downloaded episode is deleted a day after it is played, or when it falls out of the newest *N*
- a **pinned** episode is never deleted
- a background job checks every ~6 hours on Wi-Fi; "Check now" does it on demand

## On-device AI, honestly

- **Find a podcast:** the iTunes directory does the search; the local model only rewrites a vague description into a better query when a plain search finds nothing.
- **Summaries:** written by the model from the episode's transcript if the feed provides one (`podcast:transcript`), otherwise from the show notes. The episode screen says which.
- **Ask:** keyword retrieval (BM25) over what is on the phone, then the model writes a short cited answer. It does **not** have the desktop app's strict quote verification, so it shows its sources to check. A small model can be wrong.
- **No transcription yet:** most feeds do not publish transcripts, so for those only show notes are searchable. On-device speech-to-text is the next thing to test.
- The model (2.5 GB) downloads once from Hugging Face (`litert-community/gemma-4-E2B-it-litert-lm`).

## Build and install

Needs JDK 17 and the Android SDK (platform 37). On this machine they are under `E:\android-sdk`
(JDK in `E:\android-sdk\jdk`, not on PATH, so set `JAVA_HOME` or use the script below).

**One command (Windows):** build, test, boot an emulator or use an attached phone, install and launch:

```powershell
./scripts/run-local.ps1 -SetupEmulator   # first time only: installs the emulator + x86_64 image, creates AVD
./scripts/run-local.ps1                  # every run after that (add -Logcat, -ModelPath <file.litertlm>, -Serial <id>)
```

See "Phase 0" in [PLAN.md](PLAN.md) for the details. Manual steps:

```sh
./gradlew :app:testDebugUnitTest      # logic tests (feeds, retention, transcripts, search)
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Phone: Settings > About phone > tap Build number 7 times, then Developer options >
Wireless debugging (or USB debugging), pair, and run the `adb` command above.

## Release build

```sh
./gradlew :app:testDebugUnitTest :app:lintRelease :app:bundleRelease   # app/build/outputs/bundle/release/app-release.aab
```

Set these in your user-level `~/.gradle/gradle.properties`, never in this repo:

| Property | |
|---|---|
| `RECALL_STORE_FILE` | Path to the upload keystore (key alias `upload`). Without it the bundle is unsigned |
| `RECALL_STORE_PASSWORD` | Password for the keystore and the key |
| `RECALL_REPORT_URL` | HTTPS address that receives reports about AI text, sent from inside the app. Release builds stop with an error without a valid one |
| `RECALL_SUPPORT_EMAIL` | Optional support address for "Email support instead". Defaults to the address in the privacy policy |
| `RECALL_ALLOW_MISSING_REPORT_URL` | `true` allows a release build without a report address, for local testing only. Never upload such a build |

The privacy policy is [docs/legal/privacy-policy.md](docs/legal/privacy-policy.md). The app shows the same file, and the
published copy comes from `main`, so update both together.

## Status

Compiles and passes its unit tests; the feed parser was checked against real feeds
(Acquired: 217 episodes, Google DeepMind: 52). Playback, downloads, cleanup, Ask
(through a model server) and the Gemma 4 E2B download were checked on an Android 16 emulator.
**Not yet run on a real phone**, and answers from the on-device models are still untested.
