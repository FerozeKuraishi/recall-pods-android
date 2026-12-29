package app.recall.pods

import app.recall.pods.ui.PlayerControlsLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerControlsLayoutTest {

    @Test
    fun episodeDetailControlsAreSpaciousAndCentered() {
        val spec = PlayerControlsLayout.episodeDetail
        assertTrue("buttonSpacingDp should be >= 24 but was ${spec.buttonSpacingDp}", spec.buttonSpacingDp >= 24)
        assertTrue("playSizeDp should be >= 56 but was ${spec.playSizeDp}", spec.playSizeDp >= 56)
        assertTrue("skipMinTouchDp should be >= 52 but was ${spec.skipMinTouchDp}", spec.skipMinTouchDp >= 52)
        assertTrue("centerControls should be true", spec.centerControls)
        assertTrue("separateTimeRow should be true", spec.separateTimeRow)
    }

    @Test
    fun miniPlayerWideSeparatesSkipButtonsFromPlay() {
        val spec = PlayerControlsLayout.miniPlayerWide
        assertTrue("buttonSpacingDp should be >= 8 but was ${spec.buttonSpacingDp}", spec.buttonSpacingDp >= 8)
        assertTrue("playSizeDp should be >= 40 but was ${spec.playSizeDp}", spec.playSizeDp >= 40)
        assertTrue("skipMinTouchDp should be >= 48 but was ${spec.skipMinTouchDp}", spec.skipMinTouchDp >= 48)
    }

    @Test
    fun sliderTimeLabelsFormatsElapsedAndTotalWhenDurationKnown() {
        assertEquals("32:33" to "43:46", PlayerControlsLayout.sliderTimeLabels(1_953_000L, 2_626_000L))
    }

    @Test
    fun sliderTimeLabelsShowsLoadingWhenDurationUnknown() {
        assertEquals("Loading…" to "", PlayerControlsLayout.sliderTimeLabels(0L, 0L))
        assertEquals("Loading…" to "", PlayerControlsLayout.sliderTimeLabels(5_000L, -1L))
    }

    @Test
    fun screensUsePlayerControlsLayoutSpec() {
        val screensFile = File("src/main/java/app/recall/pods/ui/Screens.kt")
        val content = screensFile.readText()
        assertTrue("Screens.kt should reference PlayerControlsLayout.episodeDetail", content.contains("PlayerControlsLayout.episodeDetail"))
        assertTrue("Screens.kt should reference PlayerControlsLayout.miniPlayerWide", content.contains("PlayerControlsLayout.miniPlayerWide"))
        assertTrue("Screens.kt should reference PlayerControlsLayout.sliderTimeLabels", content.contains("PlayerControlsLayout.sliderTimeLabels"))
    }
}
