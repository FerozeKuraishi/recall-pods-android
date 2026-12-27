# IOS-04A · Qwen 4 implementation brief · Move retention unchanged

**Unrun.** Requires the committed [failing architecture test](./brief-test.md), the existing `:app` → `:shared` dependency
and the Kotlin-common runner profile from [02](../../ios/build-plan.okf.md#wu-02).
The reviewer supplies both original sources and the test as read-only context.

Return exactly two complete FILE blocks for these new files.

- `shared/src/commonMain/kotlin/app/recall/pods/policy/Retention.kt`
- `shared/src/commonMain/kotlin/app/recall/pods/policy/MemorySaverSettings.kt`

Use the corresponding `app/src/main/java/app/recall/pods/policy/` contents unchanged.
Preserve package declarations, names, defaults, visibility, ordering and constants.
No edits to tests, input files, dependencies or build scripts. No copies in a second package.
If either source now needs a platform type, stop and identify it in NOTES for review.

## Frontier reviewer only

The runner cannot remove the old files. Verify both destinations against the exact original Git content, allowing only line-ending normalization.
If either original changed since red, stop and rebase the ticket. Complete the two moves by removing **only** the two unchanged Android originals in the isolated branch.
Review the staged changes as two renames. Do not compile with duplicate definitions or remove other policy files.

Run `SharedRetentionTest`, `RetentionTest`, `ArchitectureTest`, common JVM and simulator checks and the full [build matrix](../../ios/live-ops.okf.md#build).
Verify no test changes since red. In a separate negative control, dropping the protected ID must make the behavior assertion fail.
Commit the clean green move on its own. Swift bridge, independent Swift comparison and benchmark remain in [04](../../ios/build-plan.okf.md#wu-04).
