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

- **Short description** *(max 80 chars — 76 chars)*:
  `Private podcast player with on-device AI summaries and cited transcript Q&A.`

- **Full description** *(max 4,000 chars)*:
  ```text
  Recall Pods is a calm, private podcast player built for local AI. Follow your favorite shows, download episodes on Wi-Fi, read concise episode summaries, and ask questions across everything you listen to — without creating an account, seeing ads, or sending your listening history to a developer cloud.

  LISTEN WITHOUT FRICTION
  • Clean editorial queue for your latest episodes and subscriptions
  • Background playback with Android Quick Settings media controls, headphone buttons, and one-tap Bluetooth / speaker output switching
  • Choose how many episodes to download when following a show, and protect favorite episodes from automatic storage cleanup

  SUMMARIZE & ASK YOUR LIBRARY
  • Generate plain-language "At a glance" episode summaries from feed transcripts or show notes
  • Ask natural-language questions across your episodes and jump straight to the cited source and timestamp
  • Clear disclosure of where every AI feature runs, plus built-in reporting and one-tap summary reset

  CHOOSE YOUR OWN AI PROVIDER
  • Android System AI (Gemini Nano via AICore / ML Kit on supported devices — zero extra app storage)
  • On-device LiteRT-LM models (such as Gemma 4 E2B / E4B or imported .litertlm files) running offline on your phone
  • Your own local or LAN server (Ollama or any OpenAI-compatible endpoint)

  PRIVATE BY DESIGN
  • No account, no ads, and no developer analytics server
  • Subscriptions, playback positions, transcripts, and summaries stay in private storage on your phone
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
Recall Pods runs no developer server, **but** bundles Google's official `com.google.mlkit:genai-prompt` SDK for optional Gemini Nano support. Google Play's automated SDK scanner expects ML Kit's diagnostic telemetry to be declared:
1. **Does your app collect or share any of the required user data types?** → **Yes**
2. **Is all of the user data collected by your app encrypted in transit?** → **Yes**
3. **Data deletion:** Select **"My app does not allow users to create an account"**
4. **Data types to check (Collected = Yes, Shared = No):**
   - **App info and performance → Diagnostics:**
     - Collected: **Yes** | Shared: **No**
     - Processed ephemerally: **No**
     - Data collection is required: **Yes** *(SDK diagnostics when using system AI)*
     - Purposes: **App functionality**, **Analytics**
   - **Device or other IDs → Device or other IDs:**
     - Collected: **Yes** | Shared: **No**
     - Processed ephemerally: **No**
     - Data collection is required: **Yes** *(ML Kit installation instance identifier)*
     - Purposes: **App functionality**, **Analytics**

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
- **User reporting / flagging:** Built into both AI features (**Report this answer** on the Ask screen and **Report this summary** + **Clear / Rewrite summary** on the Episode screen).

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
