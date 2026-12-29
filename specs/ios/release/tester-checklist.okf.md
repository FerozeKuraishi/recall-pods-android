---
type: live-ops
title: "Recall Pods for iOS — Checklist for iPhone testers"
description: "What the first testers try on a real iPhone, and how to report it."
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
  - resource: "../build-plan.okf.md"
    description: "Gate 02"
  - resource: "../test-spec.okf.md"
    description: "Cases 02, 03, 08 and 12"
---

# Checklist for iPhone testers

Thank you for testing Recall Pods. The app has only ever run in a simulator, so what you find on a real iPhone matters.

**You need** an iPhone with iOS 17 or later, Apple's TestFlight app and about 45 minutes. Use a public podcast and nothing private.

**How to report.** For each step write *works* or *doesn't work*, and what you saw. Add your iPhone model and iOS version. Screenshots help, but look for anything private first. TestFlight sends crash reports to Apple and to us.

## Everyone

| # | Try this | It should |
| --- | --- | --- |
| 1 | Open Add, search for a podcast and follow it | Appear in Shows, with its newest episodes in Latest |
| 2 | Wait for a download, then turn on Airplane Mode and play it | Play without a connection |
| 3 | Lock the iPhone while it plays, and leave it for five minutes | Keep playing |
| 4 | Use play, pause and skip on the lock screen and in Control Center | Do what each button says, with the right title showing |
| 5 | Play through Bluetooth or wired headphones, then disconnect them | Pause, not play out loud |
| 6 | Have someone call you, or let a timer ring, while it plays | Pause, and carry on or wait for you afterwards |
| 7 | Close the app, open it again and play the same episode | Continue near where you stopped |
| 8 | Leave "Unmetered Wi-Fi only" on in Storage, turn Wi-Fi off and start a download | Wait for Wi-Fi and use no mobile data |
| 9 | Turn Wi-Fi back on while the app is open | Start the waiting download |
| 10 | During a download, close the app and open it again | Finish the download without starting a second one |
| 11 | Protect one episode, then try a cleanup in Storage | Never offer the protected episode |
| 12 | Export your library to Files | Save a file you can open |

## If you can

| # | Try this | It should |
| --- | --- | --- |
| 13 | Turn on VoiceOver, then follow a show, play an episode and pause it | Read every button with a clear name, and say when a download finishes while its episode page is open |
| 14 | Turn on the largest text size and repeat steps 1 and 2 | Keep all text and buttons reachable |
| 15 | Play a whole episode of an hour or more | Not stop, and not use an unusual amount of battery |
| 16 | Use an iPhone that still has iOS 17 | Work the same |

## For the owner

Steps 2 to 6 and 8 to 11 supply the evidence for [Gate 02](../build-plan.okf.md#gate-02). Record the build number, iPhone model, iOS version and result of each step in the [evidence map](../evidence-map.okf.md). A step that nobody tried stays untested.
