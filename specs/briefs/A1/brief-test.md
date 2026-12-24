# Ticket A1, step 1 · A test that fails while packages import each other

Write one new file: `app/src/test/java/app/recall/pods/ArchitectureTest.kt`. Don't change any other file.
This step comes before the fix, so the first test below must FAIL on the current code. Don't weaken it.

Package `app.recall.pods`. JUnit 4 (`org.junit.Test`, `org.junit.Assert.*`), plain Kotlin, no Android and no new
libraries. Gradle runs unit tests in the `app/` folder, so the sources are at `File("src/main/java/app/recall/pods")`.

## The rule
A file in the folder on the left may only use the packages on the right. Copy this table into a
`private val allowed: Map<String, Set<String>>`:

| Package | May use |
| :--- | :--- |
| model | nothing |
| policy | nothing |
| feed | policy, model |
| diag | feed, policy, model |
| data | diag, feed, policy, model |
| ai | data, diag, feed, policy, model |
| play | data, diag, feed, policy, model |
| work | ai, data, diag, feed, policy, model |
| ui | work, play, ai, data, diag, feed, policy, model |

Files directly in `app/recall/pods/` (`RecallApp.kt`, `MainActivity.kt`) start the app and may use everything. Skip them.

## How to find what a file uses
Read each `.kt` file below a package folder. Skip lines that start with `package `. In every other line, find all
matches of `app\.recall\.pods\.([a-z]+)\.` and take group 1. This also catches full names used without an import.
Ignore a package using itself.

## Tests
1. `packagesOnlyUseTheLayersBelowThem`: collect violations as text such as `data/Sync.kt uses ai`, without
   duplicates, sorted. Assert that the list is empty with `assertEquals(emptyList<String>(), violations)`, so the
   failure message shows them.
2. `everyPackageHasARule`: the set of folder names equals `allowed.keys`. This also proves that the source folder was found.
3. `theRulesHaveNoLoops`: following `allowed` from any package never leads back to it.

On the current code, test 1 must report exactly four violations and tests 2 and 3 must pass:
`data/MemorySaver.kt uses play`, `data/Store.kt uses play`, `data/Sync.kt uses ai`, `diag/AppLogs.kt uses ai`.
