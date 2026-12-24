# Google Play Store Publishing Guide — Recall Pods (`app.recall.pods`)

## 1. Graphics & Media Ready to Upload
- **App icon (512 × 512 px, 24-bit PNG):** `store-listing/icon-512.png`
- **Feature graphic (1024 × 500 px, 24-bit PNG):** `store-listing/feature-graphic-1024x500.png`
- **Phone screenshots (2 to 8 PNG/JPEG, 9:16):** Capture 4–5 screens on your Pixel 11 Pro (`Power + Volume Down`):
  1. **Latest** screen with downloaded episodes and the mini-player bar
  2. **Episode detail** showing an on-device **At a glance** AI summary
  3. **Ask** screen showing a cited answer and timestamped **Sources**
  4. **Models & providers** showing Gemini Nano, Gemma 4, and your own server
  5. **Storage** screen showing automatic cleanup rules and protected episodes

---

## 2. Store Listing Copy (Ready to Paste)

- **App name** *(max 30 chars)*:
  `Recall Pods`

- **Support email** *(Store settings → Store listing contact details)*:
  `recallpodssupport@gmail.com`

- **Short description** *(max 80 chars — 67 chars)*:
  `Remember every podcast: private on-device AI summaries & cited Q&A.`

- **Full description** *(max 4,000 chars)*:
  ```text
  Ever remember a great idea from a podcast, but not which episode it came from?

  Recall Pods is a calm, private podcast player that helps you actually remember what you listen to. Catch up on your shows, get quick episode summaries, and ask questions across your entire library — with timestamped citations that jump straight back to the moment in the audio.

  Everything stays on your phone. No account. No ads. No cloud tracking your listening history.

  REMEMBER WHAT YOU LISTEN TO
  • Ask your library: Ask a plain-English question across your episodes and get cited answers with jump-to-timestamp sources
  • At-a-glance summaries: Read concise, on-device episode summaries generated from transcripts or show notes before you press play
  • Built-in transparency: See exactly where AI runs, rewrite or clear summaries anytime, and report bad AI responses in a tap

  CALM, FRICTION-FREE LISTENING
  • Clean, distraction-free queue for your latest episodes and subscriptions
  • Seamless background playback with Quick Settings controls, lock-screen skip buttons, headphone controls, and one-tap Bluetooth / speaker switching
  • Smart storage & data control: Choose how many episodes to keep per show, protect favorites from automatic cleanup, and switch between Wi-Fi only or mobile data downloads anytime

  YOUR AI, YOUR CHOICE — 100% UNDER YOUR CONTROL
  • Built-in phone AI: Automatically uses Android's built-in Gemini Nano (via AICore / ML Kit) on supported phones — zero extra storage
  • Offline on-device models: Download open models like Gemma 4 or lightweight IBM Granite 4.0 (LiteRT-LM), or import your own .litertlm file to run completely offline
  • Bring your own server: Optionally connect to your own local or home-network Ollama / OpenAI-compatible server

  PRIVATE BY DESIGN
  • No sign-up, no subscription paywall, and no ads
  • Your shows, listening positions, downloads, transcripts, and summaries live in private storage on your phone — never on a developer server
  ```

- **App category:**
  - Application or Game: **App**
  - Category: **Music & Audio** (Tag: **Podcasts**)
  - Free or Paid: **Free**
  - **Contains ads:** **No**

---

## 3. App Content Declarations (Policy Checklists)

### A. Privacy Policy URL
Once `FerozeKuraishi/recall-pods-android` is public on GitHub:
1. Open **Settings → Pages** in the GitHub repo.
2. Under **Build and deployment**, choose **Deploy from a branch**, branch **`main`**, folder **`/docs`**, and click **Save**.
3. Wait ~60 seconds, then paste this URL into Play Console (**Policy → App content → Privacy policy**):
   `https://ferozekuraishi.github.io/recall-pods-android/legal/privacy-policy`

### B. Data Safety Form

**Internal working notes. Do not paste this section into the store listing.** The answers below are proposals, checked against the build on branch `fix-disclosures` (R1 to R4 plus the KAI fixes) and against Google's [Data safety guidance](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en) and [ML Kit disclosure](https://developers.google.com/ml-kit/android-data-disclosure), both read 2026-12-21. The owner makes the final choices in Play Console. Google's definitions:
- "Collect" means the app sends the data off the device, even to a service the developer doesn't run.
- "Sharing" means transferring it to a third party. Transfers to a service provider working for the developer, and transfers made because of a specific user action where the user reasonably expects them, don't count as sharing.
- Data used only in memory for one request can be marked "processed ephemerally".

#### Every outbound flow in the app

| Recipient | Data sent | When | Purpose | Optional? | Encryption in transit | Retention and unknowns | Proposed answer and reason |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Podcast hosts and anything they redirect to (feeds, cover art, audio, transcripts) | Internet address, the app's user agent (`RecallPods/0.1`), and the address of the feed, image or episode requested | Following a show, the check every ~6 hours on Wi-Fi, Check now, playing, streaming, downloading, showing artwork | App functionality | Required for a podcast app | Depends on the host. Plain `http://` is allowed for media, and redirects are followed, including from `https://` to `http://` (`Net.client`, Coil's default client). Hosts often send audio through download-measurement services. | Set by each host or measurement service. Unknown. | Not declared as a listed data type: the requests carry no account, search terms or other user data the app adds, only the content address the user chose. **Owner decision:** if Google treats the request itself (IP address, which shows someone follows) as collection, declare it here. |
| Apple podcast directory (`itunes.apple.com`) | Words typed in Add, or the title of a pasted page | Searching in Add | App functionality | Optional | HTTPS | Apple's policy. Unknown. | **In-app search history: collected.** Shared: **no**, under the user-initiated exemption, because the Add screen says "A name or description is searched in Apple's podcast directory". Ephemeral: **no** (Apple's retention isn't known). |
| AI rewording, then the Apple directory | The search words go to the selected AI model, and the reworded words go to Apple | A search that finds nothing, with an AI model set up | App functionality | Optional | On-device models: not sent. Model server: as in the server row. Apple: HTTPS. | As above | Covered by the Apple row and the server row. The Add screen discloses the rewording. |
| A web page the user pastes | Request for that page | Pasting a non-feed link in Add | App functionality | Optional | As given by the link | The site's policy | Not declared: the user chose the page, and the app sends nothing beyond the request. |
| Hugging Face | Model file request, plus the user's Hugging Face token if entered | Downloading a model | App functionality | Optional | HTTPS. The token is only attached to `https://` addresses, and OkHttp drops it when a redirect changes host or scheme. | Hugging Face's policy | **Owner decision.** The token is a credential for the user's own Hugging Face account, sent at their request. Google lists no credential type; the nearest is "User IDs". Proposed: not declared, because no data about the person is sent beyond their own access token to the service they chose. |
| Google ML Kit (genai-prompt) | Device and app details, performance metrics, input and output sizes, error codes, an identifier for this installation, configured languages. **Not** prompts or answers. | Whenever the app uses ML Kit: the status check at every launch (`refreshAiState` calls `aiCoreStatus`), and generation when Android's built-in AI is selected | Diagnostics and usage analytics (Google's wording) | **Required**: the status check runs whether or not the user picks this model | HTTPS (per ML Kit) | Google's policy. ML Kit says it doesn't transfer this data to third parties. | **Diagnostics: collected, not shared, required, purpose Analytics.** **Device or other IDs: collected, not shared, required, purpose Analytics.** Ephemeral: no. ML Kit's page says nothing about prompt text, so don't claim more than the app does. |
| On-device models (LiteRT-LM, Gemini Nano inference) | Nothing leaves the phone in the app's code | Summaries, Ask, rewording with an on-device model | App functionality | Optional | n/a | The LiteRT-LM library wasn't audited for its own telemetry; the app passes it no network client | Not declared (processed on the device). |
| The user's own model server | Questions, matching excerpts, episode text, search words that need rewording, and the API key if entered | Ask, Summarize and rewording with "Your own model server" selected | App functionality | Optional | HTTPS for any server outside the home network. Plain `http://` is allowed for this phone and the home network (R1). API keys go over plain HTTP only to this phone. | The server's operator. Unknown to the developer. | **Owner decision.** By definition this is collection, because the app sends it off the device. Proposed: **Other user-generated content (questions and episode text sent for AI processing): collected, not shared** under the user-initiated exemption (the user enters the server, and Ask and Summary say text goes to it). **In-app search history** is already declared. Encryption: a home-network server can be plain HTTP, see below. |
| Developer's AI report service (`RECALL_REPORT_URL`, R4) | Report reason, the listener's note (up to 1,000 characters), the reported AI response (up to 4,000), model name, app version, a random report id. Not the question, subscriptions or credentials. | Only when the listener taps Send report, after they can review exactly what is sent | Reviewing harmful or wrong AI output | Optional | HTTPS only; release builds fail without an https address; redirects aren't followed | **Unknown:** the receiver, who reviews reports, how long they are kept and how they are deleted. Needs the owner. | **Other user-generated content: collected.** Shared: **no** if the receiver is the developer's own service or a service provider working for the developer. Purposes: **App functionality** and **Fraud prevention, security, and compliance**. Optional: yes. Ephemeral: no. |
| Email support (optional) | Nothing from the app. It opens a draft in the user's email app with the same report fields, and the user sends it. | Tapping "Email support instead" | Support | Optional | The user's email provider | The developer's mailbox | Not collected by the app; the user's email app sends it. |

#### Proposed form answers
1. **Does your app collect or share any of the required user data types?** Yes.
2. **Is all of the user data collected by your app encrypted in transit?** **Owner decision.** Everything the developer or Google receives goes over HTTPS: ML Kit, the report service, Apple and Hugging Face. A model server on the user's home network can be plain HTTP. If that flow counts as collection, the honest answer is **No**, unless the app is changed to require HTTPS for every model server. The previous answer (Yes) predates the report service and doesn't consider this.
3. **Data deletion:** the app has no accounts. Everything on the phone is deleted by clearing storage or uninstalling. For reports, users write to the support email; confirm the receiver can find and delete a report (the report id helps).
4. **Data types:**
   - **App info and performance → Diagnostics:** collected, not shared, required, Analytics (ML Kit).
   - **Device or other IDs:** collected, not shared, required, Analytics (ML Kit installation identifier).
   - **App activity → In-app search history:** collected, not shared, optional, App functionality (Apple directory, model server rewording).
   - **App activity → Other user-generated content:** collected, not shared, optional, App functionality plus Fraud prevention, security, and compliance (AI reports; text sent to the user's model server if the owner counts it).

#### Still open, for the owner
- Report receiver address, operator, reviewers, retention period and deletion process. Then add them to the privacy policy's "Reporting an AI response" section.
- The encryption-in-transit answer (item 2).
- Whether podcast-host requests and the user's model server count as collection in Google's view.
- The policy no longer says "ML Kit does not send your questions or its answers to Google". ML Kit's disclosure lists what it collects and doesn't mention prompt text, but it doesn't say this outright either. Restore the sentence only with a Google source that states it.
- Publishing: the policy at `https://ferozekuraishi.github.io/recall-pods-android/legal/privacy-policy` comes from `main`. It only matches this build once this branch is merged.

### C. Foreground Service Permissions (`FOREGROUND_SERVICE_*`)
Play Console asks why the manifest declares two foreground service types:
- **`mediaPlayback` (`PlaybackService`):**
  - *Category:* Media playback (Audio)
  - *Description:* `Plays user-initiated podcast episode audio in the background with system media notification controls, lock-screen controls, and audio output switching while the screen is off or another app is open.`
- **`dataSync` (`SystemForegroundService` via WorkManager `ModelDownloadWorker`):**
  - *Category:* Data transfer / large user-initiated file download
  - *Description:* `Downloads user-selected multi-gigabyte on-device AI model files (.litertlm) from Hugging Face with progress notification, HTTP Range resume, and SHA-256 verification so downloads do not get terminated mid-transfer when the screen turns off.`

### D. Generative AI / AI-Generated Content
- **Does your app include AI-generated content?** → **Yes** (summaries and Q&A generated from user-subscribed podcast text)
- **User reporting / flagging:** Built into both AI features (**Report this answer** on the Ask screen and **Report this summary** + **Clear / Rewrite summary** on the Episode screen). Reports are sent inside the app to the developer's report service (`RECALL_REPORT_URL`); the listener can review what is sent first. Email is optional support. Release builds fail without a valid report address.

### E. App Access, Content Rating, Target Audience & News
- **App access:** **All functionality is available without special access** (no login or credentials required).
- **Target audience:** **18 and over** (or **13–15, 16–17, 18+**; select **No** for "Appeal to children").
- **News app:** **No** (general podcast player; user chooses which RSS feeds to follow).
- **Content rating (IARC questionnaire):** Category **Utility, Productivity, Communication, or Other** (or Music/Audio player); no developer-hosted violent/sexual content, no user-to-user interaction, no location sharing, no digital purchases.

---

## 4. Personal Developer Account Release Path (Important!)
Google requires **Personal** Play Developer accounts created after Nov 2023 to complete closed testing before Production unlocks:
1. **Internal Testing (Immediate — Day 1):**
   - Upload `app/build/outputs/bundle/release/app-release.aab` to **Testing → Internal testing**.
   - Add your own Google account email to the tester list and open the opt-in link on your Pixel 11 Pro to test Play Store delivery immediately (no review wait).
2. **Closed Testing (Required 14-day gate):**
   - Promote the same release to **Testing → Closed testing (Alpha)** and submit for Google review (typically 1–3 days).
   - Invite **at least 12 testers** (friends, family, colleagues with Android phones/Google accounts) via the Closed Test opt-in link.
   - Once **12 testers stay opted in for 14 consecutive days**, the **Apply for Production** button unlocks on your Play Console Dashboard.
3. **Production:**
   - Click **Apply for Production**, answer the 3 short questions about how you tested the app, and promote your release to **Production**.
