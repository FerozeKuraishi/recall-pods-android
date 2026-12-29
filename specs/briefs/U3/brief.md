# U3 Green Brief: Spacious Playback Controls (`POD-WU-32`)

Implement `PlayerControlsLayout` and wire it into `Screens.kt` so `EpisodeDetail` and wide `MiniPlayer` have driving-friendly transport control spacing and touch targets. Do NOT edit `PlayerControlsLayoutTest.kt` or any file other than the two listed below.

## 1. Create `app/src/main/java/app/recall/pods/ui/PlayerControlsLayout.kt`
Package: `app.recall.pods.ui`

Exact API (note `fmtClock(ms: Long): String` already exists as a public function in `app.recall.pods.ui` in `Screens.kt`):
```kotlin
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
```

## 2. Edit `app/src/main/java/app/recall/pods/ui/Screens.kt`
Only apply these targeted edits (use `===EDIT app/src/main/java/app/recall/pods/ui/Screens.kt===` blocks with `<<<OLD`, `===`, `>>>`):

### Edit A: Add `ButtonDefaults` import
Right after `import androidx.compose.material3.Button`, add:
`import androidx.compose.material3.ButtonDefaults`

### Edit B: Update `SkipButton` (lines 166–185)
Current code:
```kotlin
@Composable
internal fun SkipButton(label: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Recall.colors
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { contentDescription = description },
        contentPadding = PaddingValues(horizontal = 6.dp)
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) c.text else c.muted,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}
```
Change to:
```kotlin
@Composable
internal fun SkipButton(
    label: String,
    description: String,
    enabled: Boolean,
    minTouchDp: Int = 48,
    outlined: Boolean = false,
    onClick: () -> Unit,
) {
    val c = Recall.colors
    TextButton(
        onClick = onClick,
        enabled = enabled,
        shape = if (outlined) RoundedCornerShape(28.dp) else CircleShape,
        border = if (outlined) BorderStroke(1.dp, c.border) else null,
        colors = if (outlined) ButtonDefaults.textButtonColors(containerColor = c.surface) else ButtonDefaults.textButtonColors(),
        modifier = Modifier.sizeIn(minWidth = minTouchDp.dp, minHeight = minTouchDp.dp)
            .semantics { contentDescription = description },
        contentPadding = PaddingValues(horizontal = if (outlined) 12.dp else 6.dp)
    ) {
        Text(
            label,
            fontSize = if (outlined) 14.sp else 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) c.text else c.muted,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}
```

### Edit C: Update `EpisodeDetail` transport controls (around lines 403–412)
Current code:
```kotlin
                        if (isCurrent) {
                            FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                SkipButton("−15", "Back 15 seconds", player.durationMs > 0) { player.seekBy(-15_000) }
                                PlayCircle(player.isPlaying, { player.toggle() }, 48)
                                SkipButton("+30", "Forward 30 seconds", player.durationMs > 0) { player.seekBy(30_000) }
                                Text(if (player.durationMs > 0) "${fmtClock(player.positionMs)} / ${fmtClock(player.durationMs)}" else "Loading…",
                                    fontSize = 12.sp, color = c.muted, modifier = Modifier.padding(start = 8.dp))
                            }
                            PlayerSlider(player)
                        } else {
```
Change to:
```kotlin
                        if (isCurrent) {
                            val transport = PlayerControlsLayout.episodeDetail
                            val (elapsed, total) = PlayerControlsLayout.sliderTimeLabels(player.positionMs, player.durationMs)
                            PlayerSlider(player)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(elapsed, fontSize = 12.sp, color = c.muted)
                                if (total.isNotEmpty()) Text(total, fontSize = 12.sp, color = c.muted)
                            }
                            Spacer(Modifier.height(14.dp))
                            FlowRow(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(transport.buttonSpacingDp.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                itemVerticalAlignment = Alignment.CenterVertically,
                            ) {
                                SkipButton("−15s", "Back 15 seconds", player.durationMs > 0, minTouchDp = transport.skipMinTouchDp, outlined = true) { player.seekBy(-15_000) }
                                PlayCircle(player.isPlaying, { player.toggle() }, transport.playSizeDp)
                                SkipButton("+30s", "Forward 30 seconds", player.durationMs > 0, minTouchDp = transport.skipMinTouchDp, outlined = true) { player.seekBy(30_000) }
                            }
                            Spacer(Modifier.height(10.dp))
                        } else {
```

### Edit D: Update `MiniPlayer` spacing (around lines 1091–1106)
Current code:
```kotlin
                    if (!compact) {
                        IconButton(onClick = { player.openOutputSwitcher() }) {
                            Icon(
                                Icons.Default.SpeakerGroup,
                                "Switch audio output",
                                tint = c.muted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        SkipButton("−15", "Back 15 seconds", player.durationMs > 0) { player.seekBy(-15_000) }
                    }
                    PlayCircle(player.isPlaying, { player.toggle() }, 40)
                    if (!compact) {
                        SkipButton("+30", "Forward 30 seconds", player.durationMs > 0) { player.seekBy(30_000) }
                    }
```
Change to:
```kotlin
                    val miniTransport = PlayerControlsLayout.miniPlayerWide
                    if (!compact) {
                        IconButton(onClick = { player.openOutputSwitcher() }) {
                            Icon(
                                Icons.Default.SpeakerGroup,
                                "Switch audio output",
                                tint = c.muted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        SkipButton("−15", "Back 15 seconds", player.durationMs > 0, minTouchDp = miniTransport.skipMinTouchDp) { player.seekBy(-15_000) }
                        Spacer(Modifier.width(miniTransport.buttonSpacingDp.dp))
                    }
                    PlayCircle(player.isPlaying, { player.toggle() }, miniTransport.playSizeDp)
                    if (!compact) {
                        Spacer(Modifier.width(miniTransport.buttonSpacingDp.dp))
                        SkipButton("+30", "Forward 30 seconds", player.durationMs > 0, minTouchDp = miniTransport.skipMinTouchDp) { player.seekBy(30_000) }
                    }
```

Return ONLY the `===FILE app/src/main/java/app/recall/pods/ui/PlayerControlsLayout.kt===` block and the `===EDIT app/src/main/java/app/recall/pods/ui/Screens.kt===` block(s), each ending cleanly. Do not modify any other file.
