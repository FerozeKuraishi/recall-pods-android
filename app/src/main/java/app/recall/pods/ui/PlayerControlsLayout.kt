package app.recall.pods.ui

internal data class TransportLayoutSpec(
    val playSizeDp: Int,
    val skipMinTouchDp: Int,
    val buttonSpacingDp: Int,
    val centerControls: Boolean,
    val separateTimeRow: Boolean,
)

internal object PlayerControlsLayout {
    val episodeDetail = TransportLayoutSpec(
        playSizeDp = 60,
        skipMinTouchDp = 56,
        buttonSpacingDp = 28,
        centerControls = true,
        separateTimeRow = true,
    )

    val miniPlayerWide = TransportLayoutSpec(
        playSizeDp = 40,
        skipMinTouchDp = 48,
        buttonSpacingDp = 8,
        centerControls = false,
        separateTimeRow = false,
    )

    fun sliderTimeLabels(positionMs: Long, durationMs: Long): Pair<String, String> =
        if (durationMs > 0) fmtClock(positionMs) to fmtClock(durationMs)
        else "Loading…" to ""
}
