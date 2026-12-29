package app.recall.pods.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.recall.pods.policy.RemovalBlocker
import app.recall.pods.policy.ShowMenuAction
import app.recall.pods.policy.ShowRemoval
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import app.recall.pods.ai.AiReports
import app.recall.pods.ai.Ask
import app.recall.pods.ai.BackendStatus
import app.recall.pods.ai.Source
import app.recall.pods.model.Candidate
import app.recall.pods.model.Episode
import app.recall.pods.model.Show
import app.recall.pods.model.TextSource
import java.text.DateFormat
import java.util.Date

private fun fmtDate(ts: Long) = if (ts <= 0) "" else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ts))
private fun fmtDur(s: Int) = when { s <= 0 -> ""; s >= 3600 -> "${s / 3600} h ${s % 3600 / 60} min"; else -> "${s / 60} min" }
fun fmtClock(ms: Long): String { val s = ms / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

@Composable
internal fun recallFieldColors() = Recall.colors.let { c ->
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.accent, unfocusedBorderColor = c.border, disabledBorderColor = c.border,
        focusedContainerColor = c.surface, unfocusedContainerColor = c.surface, disabledContainerColor = c.hero,
        cursorColor = c.accent, focusedLabelColor = c.accent, unfocusedLabelColor = c.muted,
        focusedLeadingIconColor = c.muted, unfocusedLeadingIconColor = c.muted,
    )
}

@Composable
private fun recallSliderColors() = Recall.colors.let { c ->
    SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.border,
        activeTickColor = c.onAccent, inactiveTickColor = c.muted)
}

/** Round play / pause control used in rows, with a full-size touch target around the circle. */
@Composable
private fun PlayCircle(playing: Boolean, onClick: () -> Unit, size: Int = 42) {
    val c = Recall.colors
    Box(
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size.dp).clip(CircleShape).background(if (playing) c.accent else c.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pause" else "Play",
                tint = if (playing) c.onAccent else c.accent, modifier = Modifier.size((size * 0.52).dp))
        }
    }
}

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

@Composable
internal fun TextLink(text: String, onClick: () -> Unit, color: Color = Recall.colors.accent, arrow: Boolean = true) {
    Row(
        Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(4.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = color, fontSize = 13.sp, modifier = Modifier.weight(1f, fill = false))
        if (arrow) { Spacer(Modifier.width(6.dp)); Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(15.dp), tint = color) }
    }
}

// ---- Latest -------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LatestScreen(vm: AppViewModel, player: PlayerState, onAdd: () -> Unit = {}, onOpen: (Episode) -> Unit) {
    val c = Recall.colors
    val onPhone = vm.inbox.count { it.downloaded }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        when {
            !vm.libraryLoaded && vm.libraryError != null -> {
                item {
                    EmptyState(Icons.Outlined.Inbox, "Could not open your library", vm.libraryError.orEmpty()) {
                        PrimaryButton("Retry", { vm.reload() })
                    }
                }
            }
            !vm.libraryLoaded -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.semantics { contentDescription = "Loading your episodes" }, color = c.accent,
                        )
                    }
                }
            }
            vm.shows.isEmpty() -> {
                item {
                    RecallCard(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), hero = true) {
                        Text("Find your first podcast", style = MaterialTheme.typography.headlineMedium, color = c.text)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Follow a show and its newest episodes download automatically, ready to play offline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.muted
                        )
                        Spacer(Modifier.height(12.dp))
                        PrimaryButton("Find a podcast", onAdd, trailingIcon = Icons.AutoMirrored.Filled.ArrowForward)
                    }
                }
            }
            else -> {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 12.dp, top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Latest",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.headlineMedium,
                            color = c.text
                        )
                        TextButton(
                            onClick = { vm.refresh() },
                            enabled = vm.busy == null
                        ) {
                            Text(
                                "Check now",
                                color = if (vm.busy == null) c.accent else c.muted
                            )
                        }
                    }
                    Text(
                        "$onPhone on phone · ${vm.shows.size} show${if (vm.shows.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
                if (vm.inbox.isEmpty()) {
                    item {
                        EmptyState(
                            Icons.Outlined.Inbox,
                            "No episodes here yet",
                            "Check for new episodes, or add another show."
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                PrimaryButton("Check now", { vm.refresh() }, enabled = vm.busy == null)
                                QuietButton("Add a show", onAdd)
                            }
                        }
                    }
                } else {
                    items(vm.inbox, key = { it.id }) { ep ->
                        EpisodeRow(ep, vm.showTitle(ep.showId), player, vm, onOpen)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EpisodeRow(ep: Episode, showTitle: String, player: PlayerState, vm: AppViewModel, onOpen: (Episode) -> Unit) {
    val c = Recall.colors
    val playing = player.currentId == ep.id && player.isPlaying
    val showArt = vm.shows.firstOrNull { it.id == ep.showId }?.artUrl
    Column(Modifier.padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().clickable { onOpen(ep) }.padding(vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            ShowArt(ep.artUrl ?: showArt, showTitle.ifBlank { ep.title }, 58.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(showTitle, fontSize = 11.sp, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(ep.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, color = c.text)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically) {
                    val meta = listOf(fmtDate(ep.pubTs), fmtDur(ep.durationS)).filter { it.isNotBlank() }.joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, fontSize = 11.sp, color = c.muted)
                    if (ep.downloaded) Tag("On phone", strong = true, icon = Icons.Default.Check) else Tag("Streams")
                    if (ep.played) Tag("Played")
                    // Only the loaded episode follows the live position, so other rows don't redraw with the clock.
                    val live = if (player.currentId == ep.id) player.positionMs else 0L
                    if (!playing) resumePositionMs(ep, player.currentId, live)?.let { Tag("Resume at ${fmtClock(it)}") }
                    if (ep.kept) Tag("Protected", icon = Icons.Default.PushPin)
                }
            }
            IconButton(onClick = { vm.toggleKept(ep) }) {
                Icon(if (ep.kept) Icons.Default.PushPin else Icons.Outlined.PushPin, if (ep.kept) "Stop protecting from cleanup" else "Protect from cleanup",
                    tint = if (ep.kept) c.ochre else c.muted, modifier = Modifier.size(20.dp))
            }
            PlayCircle(playing, {
                if (player.currentId == ep.id) player.toggle()
                else vm.playLive(ep) { player.play(it, showTitle, showArtUrl = showArt) }
            })
        }
        Hairline()
    }
}

// ---- Episode page --------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EpisodeDialog(
    ep: Episode,
    vm: AppViewModel,
    player: PlayerState,
    onManageModels: () -> Unit = {},
    onEmailLogs: () -> Unit = {},
    onClose: () -> Unit,
) {
    val c = Recall.colors
    val copy = aiCopy(vm.activeModel.runtime, vm.aiSettings.localBaseUrl)
    val live = vm.openEpisode?.takeIf { it.id == ep.id } ?: ep
    val showTitle = vm.showTitle(live.showId)
    val isCurrent = player.currentId == live.id
    var confirmRemove by rememberSaveable(live.id) { mutableStateOf(false) }
    var reporting by rememberSaveable(live.id) { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // The dialog has its own window: give it dark status/nav icons on the light paper background.
        val view = LocalView.current
        val lightBars = !isSystemInDarkTheme()
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { w ->
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = lightBars; isAppearanceLightNavigationBars = lightBars
                }
            }
        }
        // Inside this dialog, so it stays on top after a rotation.
        if (confirmRemove && live.downloaded) ConfirmRemoval(
            title = "Remove download?", confirm = "Remove", vm = vm, onClose = { confirmRemove = false },
            onConfirm = { vm.removeDownload(live) { confirmRemove = false } },
        ) {
            Text(live.title, style = MaterialTheme.typography.titleSmall, color = c.text)
            Text("The audio is deleted from this phone. The episode, its summary and its searchable text stay. It won't download again unless you choose Download.", color = c.muted)
        }
        Surface(Modifier.fillMaxSize(), color = c.bg) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                    BackLink("Back", onClose)
                }
                Hairline()
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                    item {
                        Row(verticalAlignment = Alignment.Top) {
                        ShowArt(live.artUrl ?: vm.shows.firstOrNull { it.id == live.showId }?.artUrl, showTitle.ifBlank { live.title }, 92.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(showTitle, color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                            Spacer(Modifier.height(6.dp))
                            Text(live.title, fontFamily = Serif, fontSize = 25.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp, color = c.text)
                            Spacer(Modifier.height(10.dp))
                            Text(listOf(fmtDate(live.pubTs), fmtDur(live.durationS), if (live.downloaded) "On this phone" else "Streams")
                                .filter { it.isNotBlank() }.joinToString(" · "), fontSize = 11.sp, color = c.muted)
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    RecallCard(hero = true, padding = PaddingValues(16.dp)) {
                        // The link moves to its own line when large text would squeeze the heading.
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Headphones, null, Modifier.size(15.dp), tint = c.accent)
                                Spacer(Modifier.width(8.dp)); Eyebrow("Settle in & listen", color = c.accent)
                            }
                            TextLink("Audio output", { player.openOutputSwitcher() }, arrow = false)
                        }
                        Spacer(Modifier.height(14.dp))
                        val showArt = vm.shows.firstOrNull { it.id == live.showId }?.artUrl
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
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PrimaryButton(if (live.downloaded) "Play" else "Stream", { vm.playLive(live) { player.play(it, showTitle, showArtUrl = showArt) } }, icon = Icons.Default.PlayArrow)
                                if (!live.downloaded) QuietButton("Download", { vm.download(live) }, icon = Icons.Default.Download)
                                else QuietButton("Remove", { vm.clearRemoveError(); confirmRemove = true }, icon = Icons.Default.Delete, enabled = !vm.removing)
                            }
                        }
                        if (!isCurrent) resumePositionMs(live, player.currentId, 0L)?.let {
                            Spacer(Modifier.height(8.dp))
                            Text("Resume at ${fmtClock(it)}", fontSize = 12.sp, color = c.muted)
                        }
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextLink(if (live.kept) "Stop protecting" else "Protect from cleanup", { vm.toggleKept(live) }, arrow = false)
                            TextLink(if (live.played) "Mark unplayed" else "Mark played", { vm.markPlayed(live, !live.played) }, arrow = false)
                        }
                        if (live.kept) Text("Automatic cleanup skips this episode. You can still remove it yourself.", fontSize = 12.sp, color = c.muted)
                        if (!confirmRemove) vm.removeError?.let { Spacer(Modifier.height(8.dp)); Notice(it, c.danger) }
                    }
                    Spacer(Modifier.height(30.dp))
                    Eyebrow("The big picture")
                    Spacer(Modifier.height(6.dp))
                    Text("At a glance", style = MaterialTheme.typography.headlineMedium, color = c.text)
                    Spacer(Modifier.height(14.dp))
                    val summary = live.summary
                    val liveStream = vm.streamingSummary?.takeIf { vm.summarizing == live.id }
                    when {
                        liveStream != null -> {
                            ProgressNote(copy.summaryBusy)
                            if (liveStream.isNotBlank()) {
                                Spacer(Modifier.height(12.dp))
                                Text(liveStream, fontFamily = Serif, fontSize = 17.sp, lineHeight = 30.sp, color = c.text)
                            }
                        }
                        summary != null -> {
                            Text(summary, fontFamily = Serif, fontSize = 17.sp, lineHeight = 30.sp, color = c.text)
                            Spacer(Modifier.height(8.dp))
                            Text("Written by AI. It can be wrong.", fontSize = 12.sp, color = c.muted)
                            // Where a rewrite would send the episode text, before it can be tapped.
                            if (vm.modelReady) Text("Rewrite summary: " + copy.summaryDisclosure.replaceFirstChar { it.lowercase() },
                                fontSize = 12.sp, color = c.muted)
                            Spacer(Modifier.height(4.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (vm.modelReady) TextLink("Rewrite summary", { vm.regenerateSummary(live) }, arrow = false)
                                TextLink("Clear summary", { vm.clearSummary(live) }, color = c.muted, arrow = false)
                                // Which model wrote an older summary is not stored, so the report says so.
                                if (AiReports.available) TextLink("Report this summary", { reporting = true }, color = c.muted, arrow = false)
                            }
                            if (reporting) ReportDialog("summary", summary, "${vm.activeModel.displayName} (selected when reported)") { reporting = false }
                        }
                        vm.summarizing == live.id -> ProgressNote(copy.summaryBusy)
                        !vm.modelReady -> {
                            Notice("Set up an AI model to summarize this episode.")
                            Spacer(Modifier.height(10.dp))
                            QuietButton("Choose a model", onManageModels, icon = Icons.Default.AutoAwesome, color = c.accent)
                        }
                        else -> {
                            QuietButton(copy.summarize, { vm.summarize(live) }, icon = Icons.Default.AutoAwesome, color = c.accent)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                when (live.textSource) {
                                    TextSource.FEED_TRANSCRIPT -> "From the episode's feed transcript."
                                    TextSource.LOCAL_STT -> "From the on-device transcript."
                                    TextSource.SHOW_NOTES -> "From show notes (this feed has no transcript)."
                                    TextSource.NONE -> "From the title and description."
                                } + " " + copy.summaryDisclosure,
                                fontSize = 11.sp, color = c.muted,
                            )
                        }
                    }
                    // A failed attempt leaves any saved summary in place and says so here.
                    vm.summaryError?.takeIf { it.first == live.id && vm.summarizing != live.id }?.let { (_, error) ->
                        Spacer(Modifier.height(12.dp))
                        Notice(error, c.danger)
                        if (summary != null) Text("Your saved summary was kept.", fontSize = 12.sp, color = c.muted)
                        Spacer(Modifier.height(4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (vm.modelReady) TextLink("Try again", { vm.summarize(live) }, arrow = false)
                            TextLink("Email logs", onEmailLogs, color = c.muted, arrow = false)
                        }
                    }
                    Spacer(Modifier.height(30.dp))
                    Hairline()
                    Spacer(Modifier.height(24.dp))
                    Eyebrow("From the feed")
                    Spacer(Modifier.height(6.dp))
                    Text("Show notes", style = MaterialTheme.typography.headlineSmall, color = c.text)
                    Spacer(Modifier.height(12.dp))
                    Text(live.description.ifBlank { "None provided." }.take(2500), style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    }
                }
            }
        }
    }
}

/** Confirms a deletion, stays open while it runs and shows why it failed. */
@Composable
private fun ConfirmRemoval(
    title: String, confirm: String, vm: AppViewModel, onClose: () -> Unit, onConfirm: () -> Unit,
    body: @Composable () -> Unit,
) {
    val c = Recall.colors
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = c.surface,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                body()
                vm.removeError?.let { Text(it, color = c.danger) }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !vm.removing) { Text(if (vm.removing) "Removing…" else confirm, color = if (vm.removing) c.muted else c.danger) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(if (vm.removing) "Close" else "Cancel", color = c.text) } },
    )
}

@Composable
private fun ProgressNote(text: String) {
    val c = Recall.colors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(c.accentSoft).padding(12.dp, 11.dp),
        verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(14.dp), color = c.accent, strokeWidth = 1.5.dp)
        Spacer(Modifier.width(10.dp)); Text(text, fontSize = 12.sp, color = c.accent)
    }
}

/** Muted note with an ochre rule, like the web app's `.chat-notice`. */
@Composable
private fun Notice(text: String, color: Color = Recall.colors.muted) {
    val c = Recall.colors
    Row(Modifier.fillMaxWidth().background(c.hero)) {
        Box(Modifier.width(2.dp).heightIn(min = 40.dp).background(c.ochre))
        Text(text, fontSize = 12.sp, lineHeight = 18.sp, color = color, modifier = Modifier.padding(12.dp, 11.dp))
    }
}

// ---- Shows ----------------------------------------------------------------------------------------

@Composable
fun ShowsScreen(vm: AppViewModel, player: PlayerState? = null, onAdd: () -> Unit = {}, gridState: LazyGridState = rememberLazyGridState(), onOpen: (Show) -> Unit) {
    val c = Recall.colors
    val minTile = 132.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    var menuForShowId by rememberSaveable { mutableStateOf<Long?>(null) }
    var ruleForShowId by rememberSaveable { mutableStateOf<Long?>(null) }
    var confirmRemoveShowId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickingForShowId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickerEpisodes by remember { mutableStateOf<List<Episode>>(emptyList()) }
    LazyVerticalGrid(
        GridCells.Adaptive(minTile), Modifier.fillMaxSize(), state = gridState,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp), verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = 14.dp)) {
                Eyebrow("Your listening collection")
                Spacer(Modifier.height(10.dp))
                AccentTitle("Familiar voices.", "Endless places to go.")
                Spacer(Modifier.height(12.dp))
                Text(when (vm.shows.size) {
                    0 -> "Nothing on your shelves yet."
                    1 -> "1 show on this phone. Choose how many episodes to download."
                    else -> "${vm.shows.size} shows on this phone. Choose a number of episodes or the full archive for each."
                }, style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
        }
        if (vm.shows.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(Icons.Outlined.Podcasts, "Your shelves start here", "Find a show by name, link or a vague description.",
                Modifier.padding(horizontal = 0.dp)) {
                PrimaryButton("Find a podcast", onAdd, trailingIcon = Icons.AutoMirrored.Filled.ArrowForward)
            }
        }
        items(vm.shows, key = { it.id }) { s ->
            Column(Modifier.clip(RoundedCornerShape(6.dp)).clickable { onOpen(s) }) {
                ShowArtBox(s.artUrl, s.title, Modifier.fillMaxWidth().aspectRatio(1.05f))
                Spacer(Modifier.height(10.dp))
                Text(s.title, style = MaterialTheme.typography.titleSmall, fontSize = 13.sp, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(episodeSelectionLabel(s.keepLatest), fontSize = 11.sp, color = c.muted, modifier = Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { menuForShowId = s.id }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Options for ${s.title}", modifier = Modifier.size(18.dp), tint = c.muted)
                        }
                        DropdownMenu(expanded = menuForShowId == s.id, onDismissRequest = { menuForShowId = null }) {
                            ShowRemoval.menuActions().forEach { action ->
                                when (action) {
                                    ShowMenuAction.CHOOSE_RULE -> DropdownMenuItem(
                                        text = { Text("Choose download rule") },
                                        onClick = { menuForShowId = null; ruleForShowId = s.id },
                                    )
                                    ShowMenuAction.PICK_EPISODES -> DropdownMenuItem(
                                        text = { Text("Pick episodes") },
                                        onClick = {
                                            menuForShowId = null
                                            pickingForShowId = s.id
                                            pickerEpisodes = emptyList()
                                            vm.loadEpisodesForPicker(s.id) { if (pickingForShowId == s.id) pickerEpisodes = it }
                                        },
                                    )
                                    ShowMenuAction.REMOVE_SHOW -> DropdownMenuItem(
                                        text = { Text("Remove show", color = c.danger) },
                                        onClick = { menuForShowId = null; vm.clearRemoveError(); confirmRemoveShowId = s.id },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    vm.shows.firstOrNull { it.id == ruleForShowId }?.let { target ->
        EpisodeSelectionDialog(
            showTitle = target.title, initialCount = target.keepLatest, enabled = vm.busy == null,
            onDismiss = { ruleForShowId = null },
            onConfirm = { count -> ruleForShowId = null; vm.setEpisodeSelection(target, count) },
        )
    }
    vm.shows.firstOrNull { it.id == confirmRemoveShowId }?.let { target ->
        ShowUnsubscribeDialog(
            show = target,
            loaded = player != null && ShowRemoval.blockerForShow(target.id, vm.loadedShowId) == RemovalBlocker.PLAYBACK_LOADED,
            vm = vm,
            player = player,
            onClose = { confirmRemoveShowId = null },
            onRemoved = { confirmRemoveShowId = null },
        )
    }
    vm.shows.firstOrNull { it.id == pickingForShowId }?.let { target ->
        SpecificEpisodesDialog(
            showTitle = target.title,
            episodes = pickerEpisodes,
            enabled = vm.busy == null,
            onDismiss = { pickingForShowId = null },
            onConfirm = { ids -> pickingForShowId = null; vm.downloadSpecificEpisodes(target, ids) },
        )
    }
}

@Composable
fun ShowDetail(show: Show, vm: AppViewModel, player: PlayerState, onBack: () -> Unit, onOpen: (Episode) -> Unit) {
    val c = Recall.colors
    val eps = vm.openShowEpisodes
    var choosingEpisodes by rememberSaveable(show.id) { mutableStateOf(false) }
    var pickingEpisodes by rememberSaveable(show.id) { mutableStateOf(false) }
    var confirm by rememberSaveable(show.id) { mutableStateOf(false) }
    val loaded = ShowRemoval.blocker(eps.map { it.id }.toSet(), player.currentId) == RemovalBlocker.PLAYBACK_LOADED
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                BackLink("All shows", onBack)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShowArt(show.artUrl, show.title, 100.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        if (show.author.isNotBlank()) Text(show.author, color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(show.title, fontFamily = Serif, fontSize = 26.sp, lineHeight = 31.sp, letterSpacing = (-0.6).sp, color = c.text)
                        Spacer(Modifier.height(6.dp))
                        Text("${eps.size} episode${if (eps.size == 1) "" else "s"} known", fontSize = 11.sp, color = c.muted)
                    }
                }
                Spacer(Modifier.height(20.dp))
                RecallCard(hero = true) {
                    Eyebrow("On this phone", color = c.accent)
                    Spacer(Modifier.height(8.dp))
                    Text(episodeSelectionLabel(show.keepLatest),
                        fontFamily = Serif, fontSize = 20.sp, color = c.text)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { choosingEpisodes = true }, enabled = vm.busy == null) {
                            Text("Choose episodes", color = c.accent)
                        }
                        QuietButton("Pick episodes", { pickingEpisodes = true }, enabled = vm.busy == null)
                    }
                    Hairline()
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth().toggleable(show.autoDelete, enabled = vm.busy == null, role = Role.Switch) { vm.setCleanupIncluded(show, it) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Include in cleanup", style = MaterialTheme.typography.titleSmall, color = c.text)
                            Spacer(Modifier.height(2.dp))
                            Text("Uses the cleanup rules in Storage. Protected episodes are skipped. " +
                                if (vm.memorySettings.enabled) "Automatic cleanup is on." else "Automatic cleanup is paused.",
                                fontSize = 12.sp, lineHeight = 17.sp, color = c.muted)
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = show.autoDelete, onCheckedChange = null, enabled = vm.busy == null)
                    }
                    Spacer(Modifier.height(8.dp))
                    QuietButton("Remove show", { vm.clearRemoveError(); confirm = true }, icon = Icons.Default.Delete, color = c.danger, enabled = !vm.removing)
                    if (!confirm) vm.removeError?.let { Spacer(Modifier.height(8.dp)); Notice(it, c.danger) }
                }
            }
        }
        item { SectionHeading("Every episode", "Episodes") { } }
        items(eps, key = { it.id }) { ep -> EpisodeRow(ep, show.title, player, vm, onOpen) }
    }
    if (choosingEpisodes) EpisodeSelectionDialog(
        showTitle = show.title, initialCount = show.keepLatest, enabled = vm.busy == null,
        onDismiss = { choosingEpisodes = false },
        onConfirm = { count -> choosingEpisodes = false; vm.setEpisodeSelection(show, count) },
    )
    if (pickingEpisodes) SpecificEpisodesDialog(
        showTitle = show.title,
        episodes = eps,
        enabled = vm.busy == null,
        onDismiss = { pickingEpisodes = false },
        onConfirm = { ids -> pickingEpisodes = false; vm.downloadSpecificEpisodes(show, ids) },
    )
    if (confirm) ShowUnsubscribeDialog(
        show = show, loaded = loaded, vm = vm, player = player,
        onClose = { confirm = false },
        onRemoved = { confirm = false; onBack() },
    )
}

@Composable
private fun ShowUnsubscribeDialog(show: Show, loaded: Boolean, vm: AppViewModel, player: PlayerState?, onClose: () -> Unit, onRemoved: () -> Unit) {
    val c = Recall.colors
    if (loaded) AlertDialog(
        onDismissRequest = onClose,
        containerColor = c.surface,
        title = { Text("Stop playback first", style = MaterialTheme.typography.headlineSmall) },
        text = { Text("An episode of ${show.title} is loaded in the player. Stop it to continue unsubscribing.", color = c.muted) },
        confirmButton = { TextButton(onClick = { player?.stop() }) { Text("Stop playback", color = c.accent) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = c.text) } },
    )
    else ConfirmRemoval(
        title = "Unsubscribe from ${show.title}?", confirm = "Unsubscribe", vm = vm, onClose = onClose,
        onConfirm = { vm.unsubscribe(show) { onRemoved() } },
    ) {
        Text("This deletes the show from this phone with all its episodes, downloads, summaries and searchable text. " +
            "Episodes you protected are deleted too. You can't undo this.", color = c.muted)
    }
}

// ---- Add -------------------------------------------------------------------------------------------

@Composable
fun AddScreen(vm: AppViewModel, onOpenShow: (Show) -> Unit = {}) {
    val c = Recall.colors
    val focus = LocalFocusManager.current
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = { focus.clearFocus(); keyboard?.hide(); vm.search(vm.searchDraft) }
    // Kept outside the list: the keyboard can push a row off screen, which would take its dialog with it.
    var choosingFor by rememberSaveable { mutableStateOf<String?>(null) }
    CloseKeyboardAfterDialog(choosingFor != null)
    var waiting by remember { mutableStateOf(vm.searching) }
    LaunchedEffect(vm.searching) {
        if (vm.searching) waiting = true
        else if (waiting) { waiting = false; listState.animateScrollToItem(1) }
    }
    LazyColumn(Modifier.fillMaxSize().imePadding(), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text("Find a podcast", style = MaterialTheme.typography.headlineMedium, color = c.text,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp).semantics { heading() })
            RecallCard(Modifier.padding(horizontal = 16.dp), hero = true, padding = PaddingValues(14.dp)) {
                OutlinedTextField(
                    value = vm.searchDraft, onValueChange = { vm.searchDraft = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Name or feed link") },
                    leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(6.dp), colors = recallFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { submit() }),
                )
                Spacer(Modifier.height(10.dp))
                PrimaryButton(if (vm.searching) "Searching…" else "Search", submit, Modifier.fillMaxWidth(),
                    enabled = vm.searchDraft.isNotBlank() && !vm.searching, trailingIcon = Icons.AutoMirrored.Filled.ArrowForward)
                Spacer(Modifier.height(10.dp))
                Text("A feed link opens directly. A name or description is searched in Apple's podcast directory. If nothing matches and an AI model is set up, it may rewrite your words, and the new terms are searched too.",
                    fontSize = 11.sp, lineHeight = 16.sp, color = c.muted)
            }
        }
        item(key = "outcome") {
            val error = vm.searchError
            when {
                vm.searching -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp, 16.dp), color = c.accent, trackColor = c.accentSoft)
                error != null -> Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
                    Notice(error, c.danger)
                    Spacer(Modifier.height(10.dp))
                    QuietButton("Try again", { vm.search(vm.searchedQuery) }, icon = Icons.Default.Refresh)
                }
                vm.candidates.isNotEmpty() -> SectionHeading("Results for “${vm.searchedQuery}”",
                    if (vm.candidates.size == 1) "1 show found" else "${vm.candidates.size} shows found")
                vm.searchedOnce -> EmptyState(Icons.Outlined.SearchOff, "No open feed found",
                    "Nothing matched “${vm.searchedQuery}”. Some shows are exclusive to one app. Try another name, or paste the show's website or feed link.")
            }
        }
        items(vm.candidates, key = { it.feedUrl }) { cand -> CandidateRow(cand, vm, onOpenShow) { choosingFor = cand.feedUrl } }
    }
    vm.candidates.firstOrNull { it.feedUrl == choosingFor }?.let { cand ->
        EpisodeSelectionDialog(
            showTitle = cand.title, confirmLabel = "Follow and download", enabled = vm.busy == null,
            onDismiss = { choosingFor = null },
            onConfirm = { count -> choosingFor = null; vm.subscribe(cand, count) },
        )
    }
}

@Composable
private fun CandidateRow(cand: Candidate, vm: AppViewModel, onOpenShow: (Show) -> Unit, onFollow: () -> Unit) {
    val c = Recall.colors
    val followed = vm.shows.firstOrNull { it.feedUrl == cand.feedUrl }
    Column(Modifier.padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            ShowArt(cand.artUrl, cand.title, 60.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(cand.title, style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (cand.author.isNotBlank()) Text(cand.author, fontSize = 11.sp, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (followed != null) {
                    Spacer(Modifier.height(6.dp))
                    Tag("Following", strong = true, icon = Icons.Default.Check)
                }
            }
            Spacer(Modifier.width(10.dp))
            if (followed != null) TextLink("Open show", { onOpenShow(followed) }, arrow = false)
            else PrimaryButton("Follow", onFollow, enabled = vm.busy == null)
        }
        Hairline()
    }
}

// ---- Ask -------------------------------------------------------------------------------------------

private val STARTERS = listOf(
    "What were the big ideas this week?",
    "Which episode talked about AI?",
    "What should I listen to next?",
)

@Composable
fun AskScreen(vm: AppViewModel, player: PlayerState, onManageModels: () -> Unit = {}, onEmailLogs: () -> Unit = {}) {
    val c = Recall.colors
    var q by rememberSaveable { mutableStateOf("") }
    val copy = aiCopy(vm.activeModel.runtime, vm.aiSettings.localBaseUrl)
    val listState = rememberLazyListState()
    val focus = LocalFocusManager.current
    val canAsk = vm.modelReady && !vm.aiBusy && q.isNotBlank()
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = { if (canAsk) { focus.clearFocus(); keyboard?.hide(); vm.ask(q) } }
    // Bring the answer into view once per request, then leave the scroll position to the listener.
    var shownRequest by rememberSaveable { mutableStateOf(vm.askRequest) }
    LaunchedEffect(vm.askRequest) {
        if (vm.askRequest != shownRequest) { shownRequest = vm.askRequest; listState.animateScrollToItem(1) }
    }
    // Kept outside the list for the same reason as in AddScreen.
    var reporting by rememberSaveable(vm.askRequest) { mutableStateOf(false) }
    CloseKeyboardAfterDialog(reporting)
    LazyColumn(Modifier.fillMaxSize().imePadding(), state = listState, contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Text("Ask your episodes", style = MaterialTheme.typography.headlineMedium, color = c.text,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp).semantics { heading() })
            Text("Searches available transcripts and show notes.", fontSize = 13.sp, color = c.muted,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp))
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ModelCard(vm, onManageModels)
                RecallCard(padding = PaddingValues(16.dp)) {
                    OutlinedTextField(
                        value = q, onValueChange = { q = it }, modifier = Modifier.fillMaxWidth(), enabled = vm.modelReady, minLines = 2,
                        label = { Text("Your question") },
                        placeholder = { Text("A topic, a question, a half-remembered story…", fontFamily = Serif, color = c.muted) },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = Serif, color = c.text),
                        shape = RoundedCornerShape(6.dp), colors = recallFieldColors(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { submit() }),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(copy.place, fontSize = 11.sp, color = c.accent, modifier = Modifier.weight(1f))
                        PrimaryButton("Ask", submit, enabled = canAsk, trailingIcon = Icons.AutoMirrored.Filled.ArrowForward)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(copy.askDisclosure, fontSize = 11.sp, lineHeight = 16.sp, color = c.muted)
                }
            }
        }
        if (vm.askedQuestion != null) item(key = "answer") { AnswerCard(vm, player, onEmailLogs = onEmailLogs) { reporting = true } }
        else if (vm.modelReady) item(key = "suggestions") {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
                Eyebrow("Try asking")
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    STARTERS.forEach { s ->
                        Text(s, fontSize = 12.sp, color = c.muted, modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                            .border(1.dp, c.border, RoundedCornerShape(24.dp)).clickable(role = Role.Button) { q = s }
                            .padding(horizontal = 14.dp).wrapContentHeight())
                    }
                }
            }
        }
    }
    if (reporting) ReportDialog("answer", vm.answer?.text.orEmpty(), vm.answerModel) { reporting = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCard(vm: AppViewModel, onManageModels: () -> Unit) {
    val c = Recall.colors
    val spec = vm.activeModel
    val copy = aiCopy(vm.activeModel.runtime, vm.aiSettings.localBaseUrl)
    val status = vm.backendStatus
    if (status is BackendStatus.Ready) {
        RecallCard(hero = true, padding = PaddingValues(14.dp, 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(c.accent))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("${spec.displayName} ${copy.readyWord}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.accent)
                    val detail = vm.lastAiStats?.let { "${it.backendLabel} · ${"%.0f".format(it.charsPerSecond)} chars/s" }
                        ?: copy.place
                    Text(detail, fontSize = 11.sp, color = c.muted)
                }
                TextLink("Models", onManageModels, arrow = false)
            }
        }
        return
    }
    val ui = vm.modelUi(spec)
    RecallCard(hero = true) {
        Eyebrow("AI setup", color = c.accent, dot = true)
        Spacer(Modifier.height(10.dp))
        Text(spec.displayName, style = MaterialTheme.typography.headlineSmall, color = c.text)
        val note = ui.note ?: if (ui.primary == ModelAction.DOWNLOAD) "Needed once. You can also choose another model or provider." else null
        if (note != null) {
            Spacer(Modifier.height(6.dp))
            Text(note, style = MaterialTheme.typography.bodyMedium, color = c.muted)
        }
        Spacer(Modifier.height(14.dp))
        ModelActions(spec, ui, vm, onConfigure = onManageModels) {
            QuietButton(if (ui.primary == null && !ui.progress) "Choose a model" else "Other models", onManageModels)
        }
    }
}

@Composable
private fun AnswerCard(vm: AppViewModel, player: PlayerState, onEmailLogs: () -> Unit = {}, onReport: () -> Unit) {
    val c = Recall.colors
    val copy = aiCopy(vm.activeModel.runtime, vm.aiSettings.localBaseUrl)
    val text = vm.answer?.text.orEmpty()
    val sources = vm.answer?.sources.orEmpty()
    val retry = { vm.askedQuestion?.let(vm::ask); Unit }
    RecallCard(Modifier.padding(horizontal = 16.dp).padding(top = 20.dp), padding = PaddingValues(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow("You asked", Modifier.weight(1f))
            if (sources.isNotEmpty()) Tag(if (sources.size == 1) "1 source" else "${sources.size} sources")
        }
        Spacer(Modifier.height(4.dp))
        Text(vm.askedQuestion.orEmpty(), style = MaterialTheme.typography.headlineSmall, color = c.text, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(16.dp))
        if (text.isNotBlank()) Text(text, fontSize = 15.sp, lineHeight = 27.sp, color = c.text)
        val error = vm.askError
        when {
            vm.aiBusy -> { if (text.isNotBlank()) Spacer(Modifier.height(12.dp)); ProgressNote(copy.askBusy) }
            error != null -> {
                if (text.isNotBlank()) Spacer(Modifier.height(12.dp))
                Notice(error, c.danger)
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    QuietButton("Try again", retry, icon = Icons.Default.Refresh, enabled = vm.modelReady)
                    TextLink("Email logs", onEmailLogs, color = c.muted, arrow = false)
                }
            }
            text.isBlank() -> {
                Notice("The model returned no answer. Try again or choose another model.")
                Spacer(Modifier.height(10.dp))
                QuietButton("Try again", retry, icon = Icons.Default.Refresh, enabled = vm.modelReady)
            }
            // Answers without sources are the app's own "nothing found" message, not AI output.
            AiReports.available && sources.isNotEmpty() -> TextLink("Report this answer", onReport, color = c.muted, arrow = false)
        }
        if (sources.isNotEmpty()) {
            Spacer(Modifier.height(20.dp)); Hairline(); Spacer(Modifier.height(18.dp))
            Text("Sources", fontFamily = Serif, fontSize = 22.sp, color = c.text)
            Text("Check them. AI answers can be wrong.", fontSize = 12.sp, color = c.muted)
            Spacer(Modifier.height(12.dp))
            sources.forEach { SourceCard(it, vm, player) }
        }
    }
}

@Composable
private fun SourceCard(s: Source, vm: AppViewModel, player: PlayerState) {
    val c = Recall.colors
    val origin = when (s.episode.textSource) {
        TextSource.FEED_TRANSCRIPT -> "Transcript"
        TextSource.LOCAL_STT -> "On-device transcript"
        TextSource.SHOW_NOTES -> "Show notes"
        TextSource.NONE -> "Description"
    }
    Surface(Modifier.fillMaxWidth().padding(bottom = 10.dp), shape = RoundedCornerShape(6.dp), color = c.bg, border = BorderStroke(1.dp, c.border)) {
        Column(Modifier.padding(16.dp, 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${s.number}", fontFamily = Serif, fontSize = 18.sp, color = c.ochre)
                Spacer(Modifier.width(10.dp))
                Text(vm.showTitle(s.episode.showId), fontSize = 11.sp, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Tag(origin)
            }
            Spacer(Modifier.height(6.dp))
            Text(s.episode.title, fontFamily = Serif, fontSize = 16.sp, lineHeight = 22.sp, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(Modifier.width(2.dp).fillMaxHeight().background(c.border))
                Text(excerpt(s.text), fontSize = 12.sp, lineHeight = 19.sp, color = c.muted, modifier = Modifier.padding(start = 11.dp))
            }
            val startMs = (s.startS * 1000).toLong().takeIf { it > 0L }
            Row(
                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(4.dp)).clickable(role = Role.Button) {
                    val showArt = vm.shows.firstOrNull { it.id == s.episode.showId }?.artUrl
                    vm.playLive(s.episode) { player.play(it, vm.showTitle(it.showId), showArtUrl = showArt, startPositionMs = startMs) }
                }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.PlayArrow, null, Modifier.size(15.dp), tint = c.accent)
                Spacer(Modifier.width(6.dp))
                Text(if (startMs != null) "Play from ${fmtClock(startMs)}" else "Play episode", fontSize = 13.sp, color = c.accent)
            }
        }
    }
}

/** A short quotation. The ellipsis appears only when something was cut. */
internal fun excerpt(text: String, max: Int = 280): String = text.trim().let { if (it.length <= max) it else it.take(max).trimEnd() + "…" }

// ---- shared ----------------------------------------------------------------------------------------

@Composable
fun MiniPlayer(player: PlayerState, artUrl: String? = null, onOpen: () -> Unit = {}) {
    if (player.title.isBlank()) return
    val c = Recall.colors
    Surface(
        Modifier.fillMaxWidth().padding(10.dp, 6.dp),
        shape = RoundedCornerShape(10.dp),
        color = c.hero,
        border = BorderStroke(1.dp, c.border),
        shadowElevation = 2.dp
    ) {
        BoxWithConstraints {
            val compact = maxWidth < 380.dp || LocalDensity.current.fontScale > 1.2f
            Column {
                Row(
                    Modifier.padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(6.dp))
                            .clickable(onClickLabel = "Open player", role = Role.Button, onClick = onOpen),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ShowArt(artUrl, player.subtitle.ifBlank { player.title }, 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                player.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall,
                                fontSize = 13.sp,
                                color = c.text
                            )
                            Row {
                                // The clock keeps its own space, so a long show name can never push it out.
                                Text(player.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp, color = c.muted,
                                    modifier = Modifier.weight(1f, fill = false))
                                if (player.durationMs > 0) Text(
                                    (if (player.subtitle.isBlank()) "" else " · ") + fmtClock(player.positionMs) +
                                        if (compact) "" else " / ${fmtClock(player.durationMs)}",
                                    maxLines = 1, softWrap = false, fontSize = 11.sp, color = c.muted,
                                )
                            }
                        }
                    }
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
                }
                if (player.durationMs > 0) {
                    val frac = (player.positionMs.toFloat() / player.durationMs).coerceIn(0f, 1f)
                    Box(Modifier.fillMaxWidth().height(2.dp).background(c.border)) {
                        Box(Modifier.fillMaxWidth(frac).height(2.dp).background(c.accent))
                    }
                }
            }
        }
    }
}

/** Where an unfinished episode will pick up, or null when there is nothing useful to say. */
internal fun resumePositionMs(ep: Episode, currentId: Long?, livePositionMs: Long): Long? {
    val position = if (currentId == ep.id) livePositionMs else ep.positionMs
    if (ep.played || position < 1000) return null
    return position
}

/** Previews the position while dragging and seeks once on release, so polling never fights the thumb. */
@Composable
private fun PlayerSlider(player: PlayerState) {
    var drag by remember(player.currentId) { mutableStateOf<Float?>(null) }
    if (player.durationMs <= 0) return
    Slider(
        value = (drag ?: player.positionMs.toFloat()).coerceIn(0f, player.durationMs.toFloat()),
        onValueChange = { drag = it },
        onValueChangeFinished = {
            drag?.let {
                player.seekTo(it.toLong())
                player.positionMs = it.toLong()
            }
            drag = null
        },
        valueRange = 0f..player.durationMs.toFloat(),
        colors = recallSliderColors(),
        modifier = Modifier.semantics {
            contentDescription = "Playback position"
            stateDescription = fmtClock((drag ?: player.positionMs.toFloat()).toLong())
        }
    )
}
