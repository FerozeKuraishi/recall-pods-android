# IOS-04C, step 1 · Android runs the shared retention cases

Write one new file: `app/src/test/java/app/recall/pods/RetentionContractTest.kt`. Don't change any other file.
Package `app.recall.pods`. JUnit 4 and `org.json` (both already available). Gradle runs unit tests in `app/`,
so the cases are at `File("../contracts/v1/retention.json")`. The file is shown below.

One test, `androidMatchesEverySharedCase`:
1. Parse the file. Assert `rule` is `"planRetention"` and `version` is 1.
2. Assert that there is at least one case and that case IDs are unique.
3. For each case, build `EpState` values and call `Retention.plan` with **every** parameter passed by name.
   Missing episode flags mean false. Missing `playedAt`, `downloadedAt` and `downloadedBeforeDays` mean null, never 0.
   Read IDs and times as Long.
4. Compare `download` and `delete` to the expected lists **in order**, with the case ID in the assertion message.

Collect failures from all cases before failing, so one run shows every mismatch.
