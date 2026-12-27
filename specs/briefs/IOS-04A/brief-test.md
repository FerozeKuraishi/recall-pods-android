# IOS-04A · Qwen 4 test brief · One retention owner

Prepared for [work unit 04](../../ios/build-plan.okf.md#wu-04). **Unrun.** Use only after 02 and 03.
The frontier reviewer must verify that the Android test working directory is `app/`,
`:app` already depends on the empty `:shared` and the original retention files have not moved.

Write only `app/src/test/java/app/recall/pods/SharedRetentionTest.kt` in package `app.recall.pods`.
Use JUnit 4 and Kotlin/JVM with no new dependencies. Return one FILE block. No production, fixture or build edits.

## Expected assertions

1. `retentionHasOneSharedSource` checks `Retention.kt` and `MemorySaverSettings.kt` independently.
   For each, enumerate existing files under `src/main/java/app/recall/pods/policy/` and
   `../shared/src/commonMain/kotlin/app/recall/pods/policy/`. Assert the actual relative path list equals
   the singleton shared path list. Ensure the failure reports both misplaced sources without absolute machine paths.
   Assert `../shared/build.gradle.kts` exists first to distinguish missing setup. No alternatives or skipping.
2. `retentionKeepsTheLoadedItemAndDoesNotBackfill` calls the current `Retention.plan` API directly.
   Use `now = 100 * 86_400_000L`, grace one day, `autoDelete = true`, `keepLatest = 3`,
   `protectedIds = setOf(2L)` and other defaults. Create the following `EpState` values in ascending ID order.
   All are unplayed with null played time. All flags other than those listed are false.

| ID | pubTs | Flags |
| --- | --- | --- |
| 1 | 10 | downloaded |
| 2 | 20 | downloaded, protected by the caller |
| 3 | 30 | kept and downloaded |
| 4 | 40 | none |
| 5 | 50 | autoDownloadBlocked |
| 6 | 60 | none |
| 7 | 60 | none |

Assert exact `download == [7, 6]` and `delete == [1]` using Long IDs.
The tie goes to higher ID first. The blocked fifth episode consumes a slot. The fourth must stay out.

## Reviewer check

```sh
./gradlew :app:testDebugUnitTest --tests "*SharedRetentionTest" --console=plain
```

Expect only the first test to fail because both files are still Android-owned. The business case must pass before extraction.
A compilation error, wrong working directory or a failed behavior assertion is not the intended red.
Stop after the test, review and commit it alone. The [implementation](./brief.md) is a separate call.
