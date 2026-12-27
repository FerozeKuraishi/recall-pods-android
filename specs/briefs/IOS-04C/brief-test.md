# IOS-04C, step 2 · Swift test that runs the shared retention cases

Write one new file: `ios/RecallRules/Tests/RecallRulesTests/RetentionContractTests.swift`. Don't change any other file.
Use XCTest, Foundation and `@testable import RecallRules`. It must compile on Linux with Swift 6.
The current Swift types and the cases file are shown below. `Retention.plan` is a stub that returns an empty plan, so this test must FAIL.

- Find the cases from `#filePath`: go up from the test file to the repository root (the folder that contains `contracts`), then `contracts/v1/retention.json`.
- Decode with `Decodable` structs that are private to this file. Optional flags default to false. Missing `playedAt`, `downloadedAt` and `downloadedBeforeDays` stay nil.
- One test, `testSwiftMatchesEverySharedCase() throws`: check `rule == "planRetention"`, `version == 1`, at least one case, and unique case IDs.
  For each case call `Retention.plan` with every argument, then compare `download` and `delete` in order with `XCTAssertEqual`, giving the case ID as the message.
- No force unwraps, skips, expected failures or expected values written into the test.
