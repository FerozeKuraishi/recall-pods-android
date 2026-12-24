Close. Two fixes in `app/src/main/java/app/recall/pods/work/ModelDownloadWorker.kt` only (EDIT blocks):

1. Compile error: `Unresolved reference 'OneTimeWorkRequest'` at `buildRequest`. Add `import androidx.work.OneTimeWorkRequest`
   (keep imports sorted with the other `androidx.work` imports).
2. In `enqueue`, when a job for the same model already exists, the person tapped Download again: after the
   `updateWork(...)` call also call `wake(context)` before `return`, so a job sleeping in retry backoff
   starts now if downloads are allowed (wake does nothing otherwise).
Change nothing else.
