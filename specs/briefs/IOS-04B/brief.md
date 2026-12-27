# IOS-04B · Qwen 4 Swift implementation brief · Connect the native protocol

**Unrun.** Start only after [the Swift test](./brief-test.md) is committed and the intended red is recorded.
The reviewer supplies read-only Swift protocol and domain values, the current adapter, frozen tests, v1 contract,
and the exact generated Swift-facing interface from the pinned build. Never infer generated names from Kotlin source.

Return EDIT blocks only for `ios/RecallPods/RulesBridge/RetentionAdapter.swift`.

- Preserve the public Swift protocol. Call the linked rules facade once for the complete input. No per-episode round trips.
- Translate IDs, clock and duration fields losslessly. Preserve nullable times, flags, −1, zero, separate protected IDs and order.
  Use the actual generated signatures for collections and numeric wrappers. Return a typed failure on invalid conversion.
- Preserve the output order and map the facade's failure state explicitly. An unavailable or invalid result must never authorize cleanup.
- Keep all framework types inside the adapter. No policy reimplementation, synchronous IO, escaping callbacks, forced casts,
  logging, SDK or build changes. Never edit tests or expected vectors. If a required signature is missing, return NOTES only.

## Frontier verification

Run the same focused simulator test, the full [cross-client matrix](../../ios/test-spec.okf.md#fixtures) and a device build.
Inspect the generated boundary for throws, wrong boxing and implicit defaults. Check the original tests have no diff.
Keep the [independent Swift replacement experiment](../../ios/decisions/adr-001-shared-rules.okf.md#exit-test)
in a separate target without framework linkage. Passing the adapter test alone does not close Gate 01.
