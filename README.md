# Recall Pods

An Android podcast app that stays light: subscribe to shows, get the **latest
episodes** automatically, and let old ones **delete themselves**. The AI features
(find a show, summarize, search and ask) run **on the phone** with Gemma 4 E2B
through LiteRT-LM. No cloud AI, no account.

It is the pocket companion to [Recall](../Podcasts/app), the desktop library. The phone
app starts empty and keeps only what you choose; the desktop keeps everything.

## What it does

| Tab | |
|---|---|
| **Latest** | What is on the phone, newest first. Play, pin ("Keep"), open details |
| **Shows** | Your subscriptions. Per show: keep the latest 1-10 episodes, auto-delete on/off, unsubscribe |
| **Add** | Find a show by name, an Apple Podcasts / website / RSS link, or a vague description |
| **Ask** | Questions answered from the episodes on the phone, with sources |

**Retention rules** (per show, in `policy/Retention.kt`, unit-tested):
- the newest *N* episodes are the ones worth having; unplayed ones are downloaded
- with auto-delete on, a downloaded episode is deleted a day after it is played, or when it falls out of the newest *N*
- a **pinned** episode is never deleted
- a background job checks every ~6 hours on Wi-Fi; "Check now" does it on demand

## On-device AI, honestly

- **Find a podcast:** the iTunes directory does the search; the local model only rewrites a vague description into a better query when a plain search finds nothing.
- **Summaries:** written by the model from the episode's transcript if the feed provides one (`podcast:transcript`), otherwise from the show notes. The episode screen says which.
- **Ask:** keyword retrieval (BM25) over what is on the phone, then the model writes a short cited answer. It does **not** have the desktop app's strict quote verification, so it shows its sources to check. A small model can be wrong.
- **No transcription yet:** most feeds do not publish transcripts, so for those only show notes are searchable. On-device speech-to-text is the next thing to test.
- The model (2.6 GB) downloads once from Hugging Face (`litert-community/gemma-4-E2B-it-litert-lm`).

## Build and install

Needs JDK 17 and the Android SDK (platform 37). On this machine they are under `E:\android-sdk`.

```sh
./gradlew :app:testDebugUnitTest      # logic tests (feeds, retention, transcripts, search)
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Phone: Settings > About phone > tap Build number 7 times, then Developer options >
Wireless debugging (or USB debugging), pair, and run the `adb` command above.

## Status

Compiles and passes its unit tests; the feed parser was checked against real feeds
(Acquired: 217 episodes, Google DeepMind: 52). **Not yet run on a device**: playback,
background download, and the on-device model are untested until it is installed.
