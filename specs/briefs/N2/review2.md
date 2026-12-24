Main code now compiles. Test compile errors:
  e: DownloadGateTest.kt:110:20 Unresolved reference 'ModelDownloadWorker'. (lines 110-113)
ModelDownloadWorker lives in package `app.recall.pods.work`. Add `import app.recall.pods.work.ModelDownloadWorker`
to DownloadGateTest.kt. Send one EDIT block for DownloadGateTest.kt only.
