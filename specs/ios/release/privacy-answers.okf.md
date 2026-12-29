---
type: live-ops
title: "Recall Pods for iOS — Privacy answers and policy text"
description: "Draft App Store privacy answers and the iPhone wording for the privacy policy. The owner approves both."
resource: "../index.md"
tags:
  - ios
  - release
aidlc:
  module_code: "IOS"
  phase: "release"
  status: "draft"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-29T14:30:00Z"
sources:
  - resource: "../../../docs/legal/privacy-policy.md"
    description: "Public Android policy"
  - resource: "../interface-contract.okf.md"
    description: "Everything the app sends"
---

# Privacy answers and policy text

**Draft for the owner. Nothing here is published.** The [public policy](../../../docs/legal/privacy-policy.md) still describes only the Android app. It must cover the iPhone before anyone outside the project gets a build.

## App Store privacy answers

| Question | Proposed answer | Why |
| --- | --- | --- |
| Do you or your partners collect data from this app? | No, "Data Not Collected" | The developer runs no server, and the app has no ads, analytics or other companies' code |
| Is data used for tracking? | No | Nothing links listeners to other companies' data |

Before you submit these answers, check them against [Apple's definitions](https://developer.apple.com/app-store/app-privacy-details/):

- **Apple's podcast directory** receives the words that the listener searches for, at the moment they tap Search.
- **Podcast hosts** see the request for a feed, transcript or episode, as with any website.
- **The AI server** is one that the listener chooses and connects. It is not ours.
- **Report emails** hold the AI text, a reason, an optional note, the model name and the app version. The listener reads and sends them. Apple lets an app leave out optional support requests if they meet all of its conditions.

## Privacy file in the app

[`PrivacyInfo.xcprivacy`](../../../ios/RecallPods/PrivacyInfo.xcprivacy) says that the app doesn't track and collects nothing. It gives one reason, `C617.1`: the app reads the size and date of its own downloaded files, to notice a file that changed before a cleanup. [A test](../../../scripts/test_ios_release.py) compares this with the code.

## Export compliance

App Store Connect asks whether the app uses encryption. The app uses only what iOS provides: https connections and the Keychain. This normally counts as exempt, but it is the owner's legal statement, so the app doesn't answer it in advance.

## Proposed policy text for the iPhone

> **Recall Pods for iPhone**
>
> The iPhone app has no account, ads or analytics. The developer runs no server that receives your podcasts, listening history or questions.
>
> **On your iPhone.** The app keeps your shows, listening positions, downloads, transcripts and summaries in its private storage, which is left out of iCloud and device backups. If you connect an AI server, its key is kept in the iPhone's Keychain.
>
> **What the app connects to.** All connections are encrypted (https). Each service can see your internet address and basic request details.
>
> - Podcast hosts provide feeds, transcripts and audio. They often pass audio requests through services that count downloads.
> - Apple's podcast directory receives your words when you tap Search in Add.
> - If you connect an AI server, it receives your question with matching excerpts and episode titles when you ask for an answer, or an episode's text when you ask for a summary. Its operator is responsible for how they are handled. The app has no built-in AI.
>
> **Reports.** If you report an AI answer, the app shows you the whole report and then opens your email app. Nothing is sent unless you send it. The AI text can repeat parts of your question.
>
> **Exports.** The app saves your library to a file only when you ask, in the place you choose. Anyone who can open that file can read it.
>
> **Test versions.** If you test the app through TestFlight, Apple collects crash reports and the feedback you send, and shares them with the developer. [Apple explains what it collects](https://www.apple.com/legal/privacy/data/en/test-flight/).
>
> **Deleting.** Deleting the app removes its shows, downloads and summaries. iOS can keep the AI server's key in the Keychain, so turn AI answers off in the app first.
