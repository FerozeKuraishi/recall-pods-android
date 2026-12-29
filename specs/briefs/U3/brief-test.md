# U3 Red Test Brief: PlayerControlsLayoutTest (`POD-WU-30`)

Write a JUnit 4 unit test file at `app/src/test/java/app/recall/pods/PlayerControlsLayoutTest.kt` for the layout helper `app.recall.pods.ui.PlayerControlsLayout` (which does not exist yet).

## Exact API to test
Package: `app.recall.pods.ui`
- `internal data class TransportLayoutSpec(val playSizeDp: Int, val skipMinTouchDp: Int, val buttonSpacingDp: Int, val centerControls: Boolean, val separateTimeRow: Boolean)`
- `internal object PlayerControlsLayout`:
  - `val episodeDetail: TransportLayoutSpec`
  - `val miniPlayerWide: TransportLayoutSpec`
  - `fun sliderTimeLabels(positionMs: Long, durationMs: Long): Pair<String, String>`

## Required tests in `PlayerControlsLayoutTest`
Use `org.junit.Assert.assertEquals`, `org.junit.Assert.assertTrue`, `org.junit.Test`, and `java.io.File` (package `app.recall.pods`).
Import `app.recall.pods.ui.PlayerControlsLayout`.

1. `episodeDetailControlsAreSpaciousAndCentered`:
   - `val spec = PlayerControlsLayout.episodeDetail`
   - Asserts `spec.buttonSpacingDp >= 24`
   - Asserts `spec.playSizeDp >= 56`
   - Asserts `spec.skipMinTouchDp >= 52`
   - Asserts `spec.centerControls` is true
   - Asserts `spec.separateTimeRow` is true
2. `miniPlayerWideSeparatesSkipButtonsFromPlay`:
   - `val spec = PlayerControlsLayout.miniPlayerWide`
   - Asserts `spec.buttonSpacingDp >= 8`
   - Asserts `spec.playSizeDp >= 40`
   - Asserts `spec.skipMinTouchDp >= 48`
3. `sliderTimeLabelsFormatsElapsedAndTotalWhenDurationKnown`:
   - Asserts `PlayerControlsLayout.sliderTimeLabels(1_953_000L, 2_626_000L)` equals `"32:33" to "43:46"`.
4. `sliderTimeLabelsShowsLoadingWhenDurationUnknown`:
   - Asserts `PlayerControlsLayout.sliderTimeLabels(0L, 0L)` equals `"Loading…" to ""`.
   - Asserts `PlayerControlsLayout.sliderTimeLabels(5_000L, -1L)` equals `"Loading…" to ""`.
5. `screensUsePlayerControlsLayoutSpec`:
   - Reads `File("src/main/java/app/recall/pods/ui/Screens.kt").readText()`.
   - Asserts the file contains `"PlayerControlsLayout.episodeDetail"`, `"PlayerControlsLayout.miniPlayerWide"`, and `"PlayerControlsLayout.sliderTimeLabels"`.

Return ONLY a single `===FILE app/src/test/java/app/recall/pods/PlayerControlsLayoutTest.kt===` block ending with `===END===`. Do not modify any other file.
