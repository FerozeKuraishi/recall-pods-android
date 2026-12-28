package app.recall.pods

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.recall.pods.ai.Ask
import app.recall.pods.ui.AddScreen
import app.recall.pods.ui.AiModelsDialog
import app.recall.pods.ui.AppViewModel
import app.recall.pods.ui.AskScreen
import app.recall.pods.ui.BrandHeader
import app.recall.pods.ui.EpisodeDialog
import app.recall.pods.ui.Hairline
import app.recall.pods.ui.LatestScreen
import app.recall.pods.ui.LogReportDialog
import app.recall.pods.ui.MemorySaverScreen
import app.recall.pods.ui.MiniPlayer
import app.recall.pods.ui.Recall
import app.recall.pods.ui.RecallCard
import app.recall.pods.ui.RecallTheme
import app.recall.pods.ui.ShowDetail
import app.recall.pods.ui.ShowsScreen
import app.recall.pods.ui.TextLink
import app.recall.pods.ui.formatBytes
import app.recall.pods.ui.rememberPlayer
import app.recall.pods.work.CleanupWorker
import app.recall.pods.work.RefreshWorker
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        RefreshWorker.schedule(this)
        CleanupWorker.schedule(this)
        setContent { RecallTheme { AppRoot(vm) } }
    }

    override fun onResume() {
        super.onResume()
        vm.reload()
        vm.refreshAiState()
    }
}

/** [titled] pages already show their own name as the heading. */
private enum class Tab(val label: String, val titled: Boolean = false) {
    Latest("Latest", titled = true), Shows("Shows"), Add("Add"), Ask("Ask"), Storage("Storage", titled = true)
}

/** Which destination names fit on one line in the navigation bar at this width and text size. */
private class NavLabels(private val widths: Map<String, Int>, private val slot: Int) {
    val allFit = widths.values.all { it <= slot }
    fun fits(label: String) = widths.getValue(label) <= slot
}

@Composable
private fun rememberNavLabels(): NavLabels {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp)
    val density = LocalDensity.current
    val width = LocalWindowInfo.current.containerSize.width
    return remember(style, density, width) {
        // Material puts 8 dp between the items. The extra 4 dp keeps the outer labels off the screen edges.
        val slot = with(density) { (width - (8.dp * (Tab.entries.size - 1)).roundToPx()) / Tab.entries.size - 4.dp.roundToPx() }
        NavLabels(Tab.entries.associate { it.label to measurer.measure(it.label, style, softWrap = false, maxLines = 1).size.width }, slot)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppRoot(vm: AppViewModel) {
    val c = Recall.colors
    val player = rememberPlayer()
    var tab by rememberSaveable { mutableStateOf(Tab.Latest) }
    val showsGrid = rememberLazyGridState()
    var showAiModels by rememberSaveable { mutableStateOf(false) }
    var showLogDialog by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val goAdd = { tab = Tab.Add; vm.selectShow(null) }
    val closeShow = { vm.selectShow(null) }

    // The service saves positions and finished episodes, so read them back once playback stops or changes.
    LaunchedEffect(player.isPlaying, player.currentId) {
        if (!player.isPlaying) { delay(700); vm.reload() }
    }
    LaunchedEffect(player.currentId) { vm.syncLoadedEpisode(player.currentId) }
    val navLabels = rememberNavLabels()

    val pendingMessage = vm.uiMessage
    LaunchedEffect(pendingMessage?.id) {
        val msg = pendingMessage ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(
            message = msg.text,
            actionLabel = if (msg.isError) "Email logs" else null,
            withDismissAction = msg.isError,
            duration = if (msg.isError) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        // Consumed only after it was shown, so rotation or a newer message never loses it silently.
        vm.consumeMessage(msg.id)
        if (result == SnackbarResult.ActionPerformed) showLogDialog = true
    }

    LaunchedEffect(vm.downloadSettingsRequest) {
        if (vm.downloadSettingsRequest > 0) { showAiModels = false; tab = Tab.Storage; vm.selectShow(null) }
    }

    Scaffold(
        containerColor = c.bg,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column(Modifier.statusBarsPadding()) {
                BrandHeader(page = tab.label.takeUnless { tab.titled || navLabels.fits(it) })
                Hairline()
            }
        },
        bottomBar = {
            Column {
                val nowPlaying = player.currentId?.let { id -> vm.inbox.firstOrNull { it.id == id } }
                val nowArt = nowPlaying?.artUrl ?: nowPlaying?.let { ep -> vm.shows.firstOrNull { it.id == ep.showId }?.artUrl }
                    ?: vm.shows.firstOrNull { it.title == player.subtitle }?.artUrl
                MiniPlayer(player, nowArt) { player.currentId?.let { vm.openEpisodeById(it) } }
                Hairline()
                NavigationBar(containerColor = c.sidebar, tonalElevation = 0.dp) {
                    Tab.entries.forEach { t ->
                        val labelled = navLabels.fits(t.label) && (navLabels.allFit || tab == t)
                        NavigationBarItem(
                            selected = tab == t, onClick = { tab = t; vm.selectShow(null) },
                            icon = {
                                Icon(
                                    when (t) {
                                        Tab.Latest -> Icons.Outlined.Inbox
                                        Tab.Shows -> Icons.Outlined.GridView
                                        Tab.Add -> Icons.Outlined.AddCircleOutline
                                        Tab.Ask -> Icons.Outlined.AutoAwesome
                                        Tab.Storage -> Icons.Outlined.Storage
                                    },
                                    contentDescription = t.label.takeUnless { labelled },
                                )
                            },
                            label = if (labelled) ({ Text(t.label, fontSize = 11.sp, maxLines = 1, softWrap = false) }) else null,
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = c.accent, selectedTextColor = c.accent, indicatorColor = c.accentSoft,
                                unselectedIconColor = c.muted, unselectedTextColor = c.muted,
                            ),
                        )
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad)) {
            if (vm.pendingCrashBanner) {
                RecallCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("Recall Pods closed unexpectedly last time.", style = MaterialTheme.typography.titleSmall, color = c.text)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextLink("Email logs", { showLogDialog = true }, arrow = false)
                        TextLink("Dismiss", { vm.dismissCrashBanner() }, color = c.muted, arrow = false)
                    }
                }
            }
            vm.busy?.let {
                Text(it, fontSize = 12.sp, color = c.accent, modifier = Modifier.padding(20.dp, 8.dp, 20.dp, 4.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp), color = c.accent, trackColor = c.accentSoft)
            }
            val selectedShow = vm.openShowId?.let { id -> vm.shows.firstOrNull { it.id == id } }
            BackHandler(enabled = tab == Tab.Shows && selectedShow != null) { closeShow() }
            when {
                tab == Tab.Latest -> LatestScreen(vm, player, onAdd = goAdd) { vm.openEpisodeDetail(it) }
                tab == Tab.Shows && selectedShow != null -> ShowDetail(selectedShow, vm, player, onBack = closeShow) { vm.openEpisodeDetail(it) }
                tab == Tab.Shows -> ShowsScreen(vm, player = player, onAdd = goAdd, gridState = showsGrid) { vm.selectShow(it.id) }
                tab == Tab.Add -> AddScreen(vm) { tab = Tab.Shows; vm.selectShow(it.id) }
                tab == Tab.Storage -> MemorySaverScreen(vm, player, onEmailLogs = { showLogDialog = true })
                else -> AskScreen(vm, player, onManageModels = { showAiModels = true }, onEmailLogs = { showLogDialog = true })
            }
        }
    }
    vm.openEpisode?.let { ep ->
        EpisodeDialog(ep, vm, player, onManageModels = { showAiModels = true }, onEmailLogs = { showLogDialog = true }) { vm.openEpisodeDetail(null) }
    }
    if (showAiModels) {
        AiModelsDialog(vm) { showAiModels = false }
    }
    vm.meteredDownloadPrompt?.let { spec ->
        AlertDialog(
            onDismissRequest = { vm.dismissMeteredDownload() },
            containerColor = c.surface,
            title = { Text("Download over mobile data?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    (if (spec.sizeBytes > 0L) "${spec.displayName} is ${formatBytes(spec.sizeBytes)}. " else "") +
                        "You're not on unmetered Wi-Fi, so this can use your data plan or a metered hotspot. " +
                        "You can also wait and download it on Wi-Fi.",
                    color = c.muted,
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmMeteredDownload() }) { Text("Download now", color = c.accent) }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissMeteredDownload() }) { Text("Not now", color = c.text) }
            },
        )
    }
    if (showLogDialog) {
        LogReportDialog(onHandedOff = { vm.dismissCrashBanner() }, onCleared = { vm.dismissCrashBanner() }) { showLogDialog = false }
    }
}
