# IOS-04B · Qwen 4 Swift test brief · Verify retention across the bridge

**Unrun.** This ticket follows [04A](../IOS-04A/brief.md) on the KMP path only.
The frontier reviewer first confirms the [Swift profile](../../ios/aidlc-workflow.okf.md#runner), shared scheme,
linked framework and XCTest target. Supply the actual Swift protocol, value types, current adapter,
a compiling test example and the agreed v1 vectors. The adapter must compile and currently report unavailable
for the unconnected rule. If that premise differs, return NOTES only. Do not invent missing declarations.

Write only `ios/RecallPodsTests/RetentionAdapterTests.swift` as a FILE block. Use XCTest and the real app adapter.
Use Swift-facing types. No framework imports, network, file access, wall clock, production edits or replacement scorer.
The frontier reviewer handles Xcode target membership separately if needed.

## Assertions

1. Exercise [the seven-episode case](../IOS-04A/brief-test.md) through the adapter. The result must be available.
   Assert download IDs in order, 7 then 6, and only ID 1 for deletion. Pass protection as a separate set.
2. Use a second case with all episodes, automatic cleanup on, one-day grace, now `8_640_000_000` ms.
   All four episodes are downloaded, played, unkept, unblocked, with optional age cleanup off.
   ID `4_294_967_297` was played exactly one day ago. ID `4_294_967_298` has the same time and is loaded.
   ID `4_294_967_299` has no played time. ID `4_294_967_300` was played one millisecond inside the grace period.
   Give them distinct ascending publication times 1 through 4. Require an empty download list and exactly `[4_294_967_297]` for deletion.

Availability failure is a test failure. No skip, forced unwrap, mocked implementation or expected-failure annotation.
The second test must distinguish nil from zero and reveal narrowing to 32 bits. Do not change the expected values.

## Frontier verification

Run on the Mac using the scheme and simulator from [the build matrix](../../ios/live-ops.okf.md#build),
adding `-only-testing:RecallPodsTests/RetentionAdapterTests` to the test command.
Verify both methods are discovered and fail because the adapter returns unavailable.
Resolve discovery, signing or linking issues separately. Commit red before [the implementation call](./brief.md).
