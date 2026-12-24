# Privacy policy for Recall Pods

Effective date: 2026-12-24

Contact: recallpodssupport@gmail.com

Recall Pods is an Android podcast app. It has no account and no ads. The developer runs no server that receives your subscriptions, listening history or questions. The developer receives something from the app only when you choose to send a report about an AI response, as described below.

## What stays on your phone

The app keeps these in its private storage. Android backup is turned off for the app.

- Your subscriptions, episode details, listening positions and played episodes
- Downloaded audio, transcripts, show notes and summaries
- AI models you download or import
- Your settings, including any model server address, API key or Hugging Face token you enter

## What the app connects to

Every service the app connects to can see your internet address and basic request details, as with any website.

- Podcast hosts provide feeds, cover art, audio and transcripts. Some hosts still use connections that are not encrypted. Hosts often pass audio requests through services that count downloads, and those services see the same request details.
- Apple's podcast directory receives the words you search for. If a search finds nothing and you have set up an AI model, the model may reword your search and the new words are sent too.
- If you paste a link to a web page, the app opens that page to find the podcast.
- Hugging Face provides AI models you choose to download, over an encrypted connection. A Hugging Face token you save is not sent, because none of the models the app offers needs one.

## AI features

With a downloaded model or Android's built-in AI, your questions, transcripts and summaries are processed on your phone.

If you set up your own model server, your questions, matching excerpts, episode text and podcast searches that need rewording are sent to that server. Its operator is responsible for how they are handled. A server outside your home network must use an encrypted (https) connection. A server on your home network may use an unencrypted one. An API key you enter is sent only to the address it was entered for, and never over an unencrypted connection unless the server runs on your phone.

Android's built-in AI uses Google's ML Kit, which runs the model on your phone. ML Kit sends Google information for diagnostics and usage analytics, such as device and app details, performance measurements and an identifier for this installation of the app. The app checks whether built-in AI is available each time it starts, so this can happen even if you never use it.

## Reporting an AI response

If you report an AI response, the app sends a report to the developer's report service over an encrypted connection. The report contains your reason, your note if you add one, the AI response, the model name, the app version and a random report number. Before you send it, the app shows exactly what will be sent.

The report service runs on Cloudflare, which stores the reports for the developer. It uses your internet address briefly to limit repeated requests, and does not store your internet address with the report. Reports are deleted automatically after 90 days. Cloudflare can keep them in backups for up to 30 more days.

Your question, your subscriptions and your settings are not added to the report. An AI response can repeat details from your question, so check it before you send. Reports are used only to review and improve the app's AI features.

You can also choose to email a report instead. The app then opens your email app with a draft to the contact email above, and nothing is sent unless you send that email.

## Sending diagnostic logs

The app keeps a short log of recent errors and crashes on your phone so you can share it if something goes wrong. Logs are never sent automatically. The log holds the time, an error code, the type of error and where in the app's code it happened. It does not hold the text of error messages, episode titles, links or search words.

If you choose to email diagnostic logs, the app first shows you the whole report. It contains device and app details, your active model name, your Wi-Fi download setting, recent error codes, crash details and your note if you add one. If you imported a model yourself, its name is left out. The app then opens your email app with a draft, and nothing is sent unless you send that email. Your subscriptions, questions, transcripts and keys are not added to the report.

You can also copy the report to share it yourself, or clear the saved logs in the app.

## Permissions

- Internet access, for the connections above
- Notifications, which are optional and show playback and download progress
- Background activity, for playback, downloads and checking for new episodes

## Deleting your data

You can remove downloads, unsubscribe from shows and delete AI models in the app. Clearing the app's storage or uninstalling it deletes everything the app keeps on your phone. To ask about or delete a report you sent, write to the contact address above with the day you sent it and some of its text.

## Children

Recall Pods is not directed to children under 13.

## Changes

Updates to this policy are posted on this page with a new effective date.
