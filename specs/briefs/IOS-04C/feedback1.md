# Review of RetentionContractTest.kt, round 1

Fix these two problems with EDIT blocks in `app/src/test/java/app/recall/pods/RetentionContractTest.kt`. Change nothing else.

1. `JSONArray.toList()` returns `Int` for small numbers, so `[7, 6]` never equals the `List<Long>` from `Retention.plan`.
   Read both expected lists with `getLong`, by index, into `List<Long>`.
2. `deletePlayed`, `deleteOutsideLatest` and `protectedIds` are in every case. Read them with `getBoolean` and `getJSONArray`,
   so a missing value stops the test instead of becoming false or empty.
