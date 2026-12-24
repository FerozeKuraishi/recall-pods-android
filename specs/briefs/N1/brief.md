# Ticket N1 · One honest "Wi-Fi only" network decision

The Storage setting "Wi-Fi only downloads" (`policy/DownloadPolicy.kt`, pref file `download-settings`,
key `wifi-only`, default `true`) is checked with `ConnectivityManager.isActiveNetworkMetered`. That lets
an unmetered mobile plan (5G unlimited is often reported as not metered) download over cellular, and a
failed lookup counts as unmetered, so downloads are allowed. It never checks that the network is Wi-Fi.

## Required behavior (the pure decision must give exactly this)

| Active connection | Wi-Fi only ON | Wi-Fi only OFF |
| --- | --- | --- |
| Usable unmetered Wi-Fi | ALLOWED | ALLOWED |
| Metered Wi-Fi | WAIT_FOR_WIFI | ALLOWED |
| Cellular, even if unmetered | WAIT_FOR_WIFI | ALLOWED |
| Ethernet | WAIT_FOR_WIFI | ALLOWED |
| VPN whose underlying transport is Wi-Fi only, unmetered | ALLOWED | ALLOWED |
| VPN over cellular, or with both Wi-Fi and cellular transports (ambiguous) | WAIT_FOR_WIFI | ALLOWED |
| Offline, not validated, captive portal, or unknown (lookup failed) | WAIT_FOR_CONNECTION | WAIT_FOR_CONNECTION |

Never treat "not metered" alone as Wi-Fi.

## Change `app/src/main/java/app/recall/pods/policy/DownloadPolicy.kt` (send the whole new file)
- Keep `WifiOnlyBlocked`, `wifiOnly`, `setWifiOnly`, `requiredNetworkType`, the pref file name, key and
  default exactly.
- Add `enum class NetworkDecision { ALLOWED, WAIT_FOR_WIFI, WAIT_FOR_CONNECTION }` (top level, same file).
- Add `data class NetworkFacts(val internet: Boolean, val validated: Boolean, val captivePortal: Boolean,
  val wifi: Boolean, val cellular: Boolean, val ethernet: Boolean, val otherTransport: Boolean,
  val vpn: Boolean, val notMetered: Boolean)` (top level).
- Add pure `fun decide(facts: NetworkFacts?, wifiOnly: Boolean): NetworkDecision`:
  `null` → WAIT_FOR_CONNECTION. Usable = `internet && validated && !captivePortal`; not usable →
  WAIT_FOR_CONNECTION. Wi-Fi only OFF → ALLOWED. Wi-Fi only ON → ALLOWED only if
  `wifi && !cellular && !ethernet && !otherTransport && notMetered`, else WAIT_FOR_WIFI. (`vpn` itself
  neither allows nor blocks; its underlying transports appear in the same capabilities.)
- Add `fun currentFacts(context: Context): NetworkFacts?` reading
  `ConnectivityManager.activeNetwork` and `getNetworkCapabilities(network)` inside `runCatching`
  (any exception → `null`). No active network or no capabilities → return a `NetworkFacts` with every
  field `false` (offline). Map: `internet = hasCapability(NET_CAPABILITY_INTERNET)`, `validated =
  NET_CAPABILITY_VALIDATED`, `captivePortal = NET_CAPABILITY_CAPTIVE_PORTAL`, `notMetered =
  NET_CAPABILITY_NOT_METERED`, `wifi = hasTransport(TRANSPORT_WIFI)`, `cellular = TRANSPORT_CELLULAR`,
  `ethernet = TRANSPORT_ETHERNET`, `vpn = TRANSPORT_VPN`, `otherTransport = TRANSPORT_BLUETOOTH ||
  TRANSPORT_USB || TRANSPORT_SATELLITE`-style extras — use only `TRANSPORT_BLUETOOTH`,
  `TRANSPORT_WIFI_AWARE`, `TRANSPORT_LOWPAN` and `TRANSPORT_USB` (minSdk is 31; `TRANSPORT_USB` is API 31,
  fine). Import `android.net.NetworkCapabilities`.
- Add `fun decision(context: Context): NetworkDecision = decide(currentFacts(context), wifiOnly(context))`.
- `canDownloadNow(context)` becomes `decision(context) == NetworkDecision.ALLOWED`.
- Add `fun waitingMessage(decision: NetworkDecision): String`:
  WAIT_FOR_WIFI → `"Downloads are set to Wi-Fi only. Connect to Wi-Fi or allow mobile data in Storage."`,
  WAIT_FOR_CONNECTION → `"No usable internet connection right now. Downloads can start once you're online."`,
  ALLOWED → `""`.
- Remove `isMetered` and `allowsDownload` (the callers below are updated).

## Update callers (EDIT blocks)
1. `data/Sync.kt` in `download(context, episodeId)`: replace
   `if (!DownloadPolicy.canDownloadNow(context)) throw WifiOnlyBlocked()` with
   `DownloadPolicy.decision(context).let { if (it != NetworkDecision.ALLOWED) throw WifiOnlyBlocked(DownloadPolicy.waitingMessage(it)) }`
   and import `app.recall.pods.policy.NetworkDecision`.
2. `data/Sync.kt` in `refreshShow`: keep `!DownloadPolicy.canDownloadNow(context)` as is (it now uses
   the new decision). No other change there.
3. `ui/AppViewModel.kt` in the model download function, replace
   ```
   if (wifiOnlyDownloads && DownloadPolicy.isMetered(app)) {
       postInfo("Queued ${spec.displayName}. Waiting for Wi-Fi (change in Storage).")
   }
   ```
   with
   ```
   when (DownloadPolicy.decision(app)) {
       NetworkDecision.WAIT_FOR_WIFI -> postInfo("Queued ${spec.displayName}. Waiting for Wi-Fi (change in Storage).")
       NetworkDecision.WAIT_FOR_CONNECTION -> postInfo("Queued ${spec.displayName}. It will start once you're online.")
       NetworkDecision.ALLOWED -> Unit
   }
   ```
   and add `import app.recall.pods.policy.NetworkDecision` next to the existing
   `import app.recall.pods.policy.WifiOnlyBlocked`.

## Tests: EDIT `app/src/test/java/app/recall/pods/DownloadAndLogsTest.kt`
Replace ONLY the test `download policy allows metered networks only when wifi only is off` (it uses the
removed `allowsDownload`) with tests of `DownloadPolicy.decide` covering every row of the table for both
settings, using a helper
`private fun net(wifi: Boolean = false, cellular: Boolean = false, ethernet: Boolean = false, vpn: Boolean = false, notMetered: Boolean = true, validated: Boolean = true, captive: Boolean = false, internet: Boolean = true, other: Boolean = false) = NetworkFacts(internet, validated, captive, wifi, cellular, ethernet, other, vpn, notMetered)`.
Include: unmetered cellular is WAIT_FOR_WIFI with Wi-Fi only on; `decide(null, true)` and
`decide(null, false)` are WAIT_FOR_CONNECTION; an all-false offline facts value is WAIT_FOR_CONNECTION
for both; Wi-Fi with `validated = false` is WAIT_FOR_CONNECTION; captive portal Wi-Fi is
WAIT_FOR_CONNECTION; VPN over Wi-Fi allowed; VPN with Wi-Fi + cellular waits; `waitingMessage` texts.
Add imports `app.recall.pods.policy.NetworkDecision` and `app.recall.pods.policy.NetworkFacts`. Leave all
other tests in the file untouched.
