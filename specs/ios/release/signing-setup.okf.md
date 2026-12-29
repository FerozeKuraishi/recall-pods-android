---
type: live-ops
title: "Recall Pods for iOS — Setting up signing"
description: "What the owner does once, before the first signed build."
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
  - resource: "../../../.github/workflows/ios-release.yml"
    description: "Signing job"
  - resource: "../decisions/adr-018-signing-on-request.okf.md"
    description: "Signing only on request"
---

# Setting up signing

**Not started.** The [signing job](../../../.github/workflows/ios-release.yml) is off, and there is no Apple account yet. [IOS-ADR-018](../decisions/adr-018-signing-on-request.okf.md) explains the choices. The job has never signed anything, so expect to correct something on its first run.

Do the steps in this order. **Never put a password, key or certificate in the repository, an issue or a chat with an AI.**

## 1. Apple account

1. [Join the Apple Developer Program](https://developer.apple.com/programs/enroll/). It costs 99 USD a year, and Apple checks your identity.
2. Under Identifiers, register the app ID `app.recall.pods`. It needs no extra capabilities.
3. In App Store Connect, create the app "Recall Pods". This also shows whether the name is free.

## 2. Certificate and profile, from Windows

Run these in Git Bash, in a folder outside the repository. Choose a strong password when asked.

```sh
openssl req -new -newkey rsa:2048 -keyout ios.key -out ios.csr -subj "//CN=Recall Pods"
# On developer.apple.com, create an "Apple Distribution" certificate from ios.csr and download distribution.cer
openssl x509 -inform DER -in distribution.cer -out ios.pem
openssl pkcs12 -export -inkey ios.key -in ios.pem -out ios.p12   # if "openssl version" says 3 or later, add -legacy
```

Then create an "App Store Connect" distribution profile for `app.recall.pods` with that certificate, and download it. Keep `ios.key` and its password somewhere safe. Both the certificate and the profile expire after a year.

## 3. Upload key

In App Store Connect, under Users and Access, create an API key for this job. Start with the Developer role, and give it more only if Apple refuses the check. It can be downloaded once.

## 4. GitHub

1. In the repository's settings, create the environment `ios-release` **before anything else here**. Add yourself as a required reviewer and allow only the `main` branch. Without this, a run wouldn't wait for you.
2. Add these secrets to that environment, not to the repository. `base64 -w0 <file>` prints a file in the form needed.

| Secret | Value |
| --- | --- |
| `IOS_CERTIFICATE_P12` | `ios.p12` in base64 |
| `IOS_CERTIFICATE_PASSWORD` | The password you chose for `ios.p12` |
| `IOS_PROFILE` | The downloaded profile in base64 |
| `IOS_API_KEY` | The text of the `.p8` file |
| `IOS_API_KEY_ID` | The key's ID |
| `IOS_API_ISSUER_ID` | The issuer ID shown above the keys |

3. Set the repository variable `IOS_SIGNING` to `on`.

## 5. First run

1. Start "Signed iPhone build" on `main` with the upload box unticked, and approve it. The job signs the app and asks Apple to check it. It sends nothing to testers.
2. Read the result, and decide on [Gate 03](../build-plan.okf.md#gate-03) for that commit.
3. Run it again with the box ticked to send it to TestFlight.

To stop, set `IOS_SIGNING` to `off`. If a key may have leaked, revoke it on Apple's site first, then delete the secret.
