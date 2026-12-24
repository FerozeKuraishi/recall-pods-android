# Write one file: `app/src/test/java/app/recall/pods/GraniteCatalogTest.kt`

Your whole answer is ONE complete FILE block for this path, implementing every test listed below. No other
files, no EDIT blocks, nothing left empty. The code under test is attached (`ai/ModelCatalog.kt`,
`ai/CrashGuard.kt` for `openFailureMessage(spec, verified)`, `ui/ModelActions.kt` for `modelUi`/`ModelState`/`ModelAction`,
`ai/LlmBackend.kt` for `ModelSpec`/`BackendStatus`/`Compatibility`). `AiUtilsTest.kt` is attached as a style
example and shows the local ServerSocket pattern and `Net.download`. Package `app.recall.pods`; import from
`app.recall.pods.ai`, `app.recall.pods.ui` and `app.recall.pods.feed.Net`. JUnit 4. Use
`java.nio.file.Files.createTempDirectory` and delete the directory in `finally`.

## Background
The 350M entry now has: id `ModelCatalog.GRANITE_4_350M_ID`, fileName "granite-4.0-350m.litertlm",
downloadUrl "https://huggingface.co/litert-community/granite-4.0-350m-litert-lm/resolve/6f1e9bce89b174930a79de82d0dcdede708f8c34/granite-4.0-350m_q8_ekv1280.litertlm",
sizeBytes 468_209_584L, sha256 "c8e9a29493f62b7c44461fb36980987c4c1454c75e95f57ba0539a8edc9dce76", contextTokens 1280,
licenseName "Apache-2.0". `ModelCatalog.markVerified`, `clearVerified`, `isVerified`, `verifyNow`, `verifiedMarker` exist.

## Tests
   - The 350M entry has exactly the id, fileName, URL, size, sha256, `contextTokens == 1280`, license
     "Apache-2.0" above, and its notes mention "litert-community". The 1B entry still has `downloadUrl == null`.
   - `modelUi(ModelState(spec350m, selected = false, installed = false, Compatibility.RECOMMENDED, status = null, fileDownloadId = null, systemDownloading = false)).primary == ModelAction.DOWNLOAD`.
   - An existing import under the same name stays usable: with `installed = true` (and `BackendStatus.Ready`)
     primary is `ModelAction.USE` and secondary `ModelAction.DELETE`; nothing offers DOWNLOAD.
   - Markers, in a temp directory with `val spec = ModelCatalog.builtIn.first { it.id == ModelCatalog.GRANITE_4_350M_ID }.copy(sizeBytes = 3, sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")` (SHA-256 of "abc"):
     a file "abc" with no marker is not verified; after `markVerified` it is; after
     `file.setLastModified(file.lastModified() - 10_000)` it is not; after `markVerified` again then
     writing "abcd" (length changes) it is not; a spec copy with `sha256 = null` is never verified;
     `clearVerified` removes the marker.
   - `verifyNow`: a fresh "abc" file with no marker returns true and leaves a marker, so `isVerified` is true;
     a file "abd" (right size, wrong content) returns false and leaves no marker; a file "ab" returns false.
   - `openFailureMessage(spec350m, verified = false)` contains "download it again"; an imported spec
     (`downloadUrl = null`) gives the "Import it again" text; `verified = true` starts with "IBM Granite 4.0 350M closed the app".
   - A truncated download is never activated: a local `ServerSocket` (like `AiUtilsTest.downloadKeepsOnlyAFileThatMatchesItsChecksum`)
     answers `HTTP/1.1 200 OK\r\nContent-Length: 3\r\nConnection: close\r\n\r\nab` and closes; `Net.download(url, dest, expectedSha256 = <sha of abc>)`
     throws an `IOException` (use `assertThrows(java.io.IOException::class.java)`), and `dest` does not exist.

