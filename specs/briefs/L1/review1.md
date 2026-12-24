Build compiles; 115 of 116 tests pass. Reviewer findings, fix exactly these two and change nothing else:

1. FAILING TEST `email body never exceeds the limit or splits an emoji`. Bug in `buildEmailBody`:
   `scrubbed.take(cut)` keeps characters 0 until cut-1, so a pair is split when the LAST kept
   character `scrubbed[cut - 1]` is a high surrogate. Your code checks `scrubbed[cut]` instead.
   Change the check to `if (cut > 0 && scrubbed[cut - 1].isHighSurrogate()) cut--`.

2. Test `cause cycles do not loop` asserts nothing (`frames.size >= 0` is always true) and would hang
   forever if the loop broke. Make it `@Test(timeout = 2_000)` and assert that
   `frames.count { it.startsWith("caused by") } == 1` (a is the top, b is shown once as a cause, then the
   cycle back to a is stopped).

Send EDIT blocks for AppLogs.kt and DownloadAndLogsTest.kt only.
