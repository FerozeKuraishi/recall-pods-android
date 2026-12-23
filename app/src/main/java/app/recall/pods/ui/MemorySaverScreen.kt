package app.recall.pods.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.recall.pods.BuildConfig
import app.recall.pods.ai.DeviceProfiler
import app.recall.pods.data.CleanupFile
import app.recall.pods.model.Episode
import app.recall.pods.policy.MemorySaverSettings
import app.recall.pods.policy.NetworkDecision
import app.recall.pods.work.CleanupWorker
import app.recall.pods.work.RefreshWorker
import java.util.Locale

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> String.format(Locale.getDefault(), "%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000L -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1_000.0)
    else -> "$bytes B"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemorySaverScreen(vm: AppViewModel, player: PlayerState, onEmailLogs: () -> Unit = {}) {
    val c = Recall.colors
    val settings = vm.memorySettings
    val storage = vm.storage
    var approved by remember { mutableStateOf<List<CleanupFile>?>(null) }
    LaunchedEffect(player.currentId) { vm.reloadStorage() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Text("Storage", style = MaterialTheme.typography.headlineMedium, color = c.text,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp).semantics { heading() })
        }
        item {
            RecallCard(Modifier.padding(horizontal = 16.dp), hero = true) {
                Eyebrow("Clean now", color = c.accent, dot = true)
                Spacer(Modifier.height(10.dp))
                Text(when {
                    vm.cleaning -> "Cleaning selected files…"
                    vm.storageLoading -> "Checking eligible files…"
                    storage == null -> "Storage is unavailable."
                    storage.candidates.isEmpty() -> "Nothing to clean right now."
                    else -> "Up to ${formatBytes(storage.reclaimableBytes)} can be freed"
                }, fontFamily = Serif, fontSize = 22.sp, lineHeight = 28.sp, color = c.text)
                if (storage != null && storage.candidates.isNotEmpty() && !vm.cleaning)
                    Text("${storage.candidates.size} file${if (storage.candidates.size == 1) "" else "s"}", fontSize = 12.sp, color = c.muted)
                Spacer(Modifier.height(8.dp))
                Text("Episode history and text stay available. Removed audio can be streamed or downloaded again from Shows; it won't download again automatically.",
                    fontSize = 12.sp, lineHeight = 18.sp, color = c.muted)
                Spacer(Modifier.height(16.dp))
                PrimaryButton("Review cleanup", { approved = storage?.candidates }, icon = Icons.Default.CleaningServices,
                    enabled = !vm.cleaning && !vm.storageLoading && vm.busy == null && storage?.candidates?.isNotEmpty() == true)
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            RecallCard(Modifier.padding(horizontal = 16.dp), padding = PaddingValues(vertical = 4.dp)) {
                FlowRow(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                    Eyebrow("Files on this phone")
                    TextButton(onClick = vm::reloadStorage, enabled = !vm.storageLoading && !vm.cleaning) {
                        Icon(Icons.Default.Refresh, null, Modifier.padding(end = 6.dp), tint = c.accent); Text("Refresh", color = c.accent, fontSize = 12.sp)
                    }
                }
                if (vm.storageLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 18.dp), color = c.accent, trackColor = c.accentSoft)
                if (storage != null) Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                    StorageRow("Audio", storage.audioBytes)
                    StorageRow("Unfinished downloads", storage.unfinishedBytes)
                    StorageRow("Models", storage.modelBytes)
                }
                else if (!vm.storageLoading) Text("Storage is unavailable. Tap Refresh to try again.", fontSize = 13.sp, color = c.muted,
                    modifier = Modifier.padding(18.dp))
                Hairline()
                Text("Cleanup never touches protected episodes, the current player item, summaries, transcripts or AI model files.",
                    fontSize = 11.sp, lineHeight = 16.sp, color = c.muted, modifier = Modifier.padding(18.dp, 12.dp))
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            RecallCard(Modifier.padding(horizontal = 16.dp)) {
                Eyebrow("Downloads")
                Spacer(Modifier.height(6.dp))
                Column(Modifier.selectableGroup()) {
                    Row(
                        Modifier.fillMaxWidth().selectable(
                            selected = vm.wifiOnlyDownloads,
                            role = Role.RadioButton,
                            onClick = { if (!vm.wifiOnlyDownloads) vm.updateWifiOnlyDownloads(true) },
                        ).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        RadioButton(selected = vm.wifiOnlyDownloads, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = c.accent))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Unmetered Wi-Fi only", fontSize = 15.sp, color = c.text)
                            Text("Recommended. Waits on mobile data, Ethernet, hotspots and other metered Wi-Fi.", fontSize = 12.sp, lineHeight = 17.sp, color = c.muted)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().selectable(
                            selected = !vm.wifiOnlyDownloads,
                            role = Role.RadioButton,
                            onClick = { if (vm.wifiOnlyDownloads) vm.updateWifiOnlyDownloads(false) },
                        ).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        RadioButton(selected = !vm.wifiOnlyDownloads, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = c.accent))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Any network, including mobile data", fontSize = 15.sp, color = c.text)
                            Text("Can use your data plan. AI models show their size and ask first.", fontSize = 12.sp, lineHeight = 17.sp, color = c.muted)
                        }
                    }
                }
                Text("Applies to episode audio, transcripts and AI model files. Streaming, search, feed checks and artwork use any connection. Android sets up Gemini Nano on its own.", fontSize = 11.sp, lineHeight = 16.sp, color = c.muted)
                Spacer(Modifier.height(6.dp))
                Text(
                    when (vm.networkDecision) {
                        NetworkDecision.ALLOWED -> "Right now: downloads can run."
                        NetworkDecision.WAIT_FOR_WIFI -> "Right now: waiting for unmetered Wi-Fi."
                        NetworkDecision.WAIT_FOR_CONNECTION -> "Right now: offline. Downloads wait until you're online."
                    },
                    fontSize = 12.sp,
                    color = if (vm.networkDecision == NetworkDecision.ALLOWED) c.muted else c.ochre,
                )
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            RecallCard(Modifier.padding(horizontal = 16.dp), hero = true) {
                CleanupToggle("Automatic cleanup", "Checks about every 6 hours, including offline, and during episode refreshes.",
                    settings.enabled, !vm.cleaning) { vm.updateMemorySettings(settings.copy(enabled = it)) }
                if (!settings.enabled) {
                    Spacer(Modifier.height(8.dp))
                    Text("Paused. You can still review and clean now.", fontSize = 12.sp, color = c.ochre)
                }
            }
        }
        item { SectionHeading("Your rules", "What to clear") }
        item {
            RecallCard(Modifier.padding(horizontal = 16.dp), padding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
                Text("An episode is eligible when it matches any selected rule.", fontSize = 12.sp, color = c.muted, modifier = Modifier.padding(vertical = 10.dp))
                Hairline()
                RuleBlock {
                    CleanupToggle("Played episodes", "Remove audio after an episode has been marked played.",
                        settings.deletePlayed, !vm.cleaning) { vm.updateMemorySettings(settings.copy(deletePlayed = it)) }
                    if (settings.deletePlayed) DaysChoice(MemorySaverSettings.PLAYED_DAYS, settings.playedAfterDays, !vm.cleaning) {
                        vm.updateMemorySettings(settings.copy(playedAfterDays = it))
                    }
                }
                Hairline()
                RuleBlock {
                    CleanupToggle("Beyond the latest episodes", "Remove audio outside each show's episode limit, including unplayed episodes. Does not apply to shows set to All episodes.",
                        settings.deleteOutsideLatest, !vm.cleaning) { vm.updateMemorySettings(settings.copy(deleteOutsideLatest = it)) }
                }
                Hairline()
                RuleBlock {
                    CleanupToggle("Old downloads", "Remove audio based on time since download, including unplayed episodes.",
                        settings.deleteOldDownloads, !vm.cleaning) { vm.updateMemorySettings(settings.copy(deleteOldDownloads = it)) }
                    if (settings.deleteOldDownloads) DaysChoice(MemorySaverSettings.DOWNLOAD_DAYS, settings.downloadedBeforeDays, !vm.cleaning) {
                        vm.updateMemorySettings(settings.copy(downloadedBeforeDays = it))
                    }
                }
                Hairline()
                RuleBlock {
                    CleanupToggle("Unfinished episode downloads", "Remove incomplete episode files left for at least 1 day. Active downloads are protected.",
                        settings.deleteUnfinished, !vm.cleaning) { vm.updateMemorySettings(settings.copy(deleteUnfinished = it)) }
                }
            }
        }
        item {
            SectionHeading("Per show", "Included shows")
            Text("Excluding a show protects all its downloads. This is the same setting as auto-delete in Shows. New subscriptions are included by default.",
                fontSize = 12.sp, lineHeight = 18.sp, color = c.muted, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp))
            if (vm.shows.isEmpty()) Text("Subscribe to a show to choose its cleanup options.", fontSize = 13.sp, color = c.muted,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
        items(vm.shows, key = { it.id }) { show ->
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(
                    Modifier.fillMaxWidth().toggleable(show.autoDelete, enabled = !vm.cleaning, role = Role.Switch) { vm.setCleanupIncluded(show, it) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShowArt(show.artUrl, show.title, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(show.title, style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 1)
                        Text(episodeSelectionLabel(show.keepLatest), fontSize = 11.sp, color = c.muted)
                    }
                    Switch(checked = show.autoDelete, onCheckedChange = null, enabled = !vm.cleaning)
                }
                Hairline()
            }
        }
        item {
            Spacer(Modifier.height(20.dp))
            AboutCard(onEmailLogs)
        }
        if (BuildConfig.DEBUG) item {
            Spacer(Modifier.height(20.dp))
            RecallCard(Modifier.padding(horizontal = 16.dp)) {
                Eyebrow("Developer tools (debug build)", color = c.ochre, dot = true)
                Spacer(Modifier.height(8.dp))
                val facts = vm.deviceFacts
                Text("${DeviceProfiler.classifyTier(facts).label} · ${facts.primaryAbi} · " +
                    "Active: ${vm.activeModel.displayName}", fontSize = 12.sp, color = c.muted)
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuietButton("Run RefreshWorker", { vm.debugRunRefreshWorker() })
                    QuietButton("Run CleanupWorker", { vm.debugRunCleanupWorker() })
                    QuietButton("Unload AI RAM", { vm.unloadAiModel() })
                }
            }
        }
    }
    approved?.let { files -> CleanupReview(files, onClose = { approved = null }) { approved = null; vm.cleanStorage(it) } }
}

/** The captured files that are still ticked. Never adds files that were not in the preview. */
internal fun selectedCleanup(files: List<CleanupFile>, unchecked: Set<String>): List<CleanupFile> = files.filterNot { it.path in unchecked }

@Composable
private fun CleanupReview(files: List<CleanupFile>, onClose: () -> Unit, onRemove: (List<CleanupFile>) -> Unit) {
    val c = Recall.colors
    var unchecked by remember(files) { mutableStateOf(emptySet<String>()) }
    val selected = selectedCleanup(files, unchecked)
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = c.surface,
        title = {
            Text(if (selected.isEmpty()) "No files selected" else "Remove ${selected.size} file${if (selected.size == 1) "" else "s"}?",
                style = MaterialTheme.typography.headlineSmall)
        },
        text = {
            LazyColumn {
                item {
                    Text(if (selected.isEmpty()) "Tick at least one file to remove it."
                        else "Up to ${formatBytes(selected.sumOf { it.bytes })} will be freed. Protected episodes and the current player item stay.",
                        color = c.muted, modifier = Modifier.padding(bottom = 8.dp))
                }
                items(files, key = { it.path }) { file ->
                    val checked = file.path !in unchecked
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(checked, role = Role.Checkbox) { unchecked = if (it) unchecked - file.path else unchecked + file.path }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = c.accent, checkmarkColor = c.surface))
                        Column(Modifier.weight(1f)) {
                            Text(file.title, style = MaterialTheme.typography.bodyMedium, color = c.text)
                            Text("${if (file.unfinished) "Unfinished download" else "Episode audio"} · ${formatBytes(file.bytes)}",
                                fontSize = 12.sp, color = c.muted)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onRemove(selected) }, enabled = selected.isNotEmpty()) {
                Text("Remove files", color = if (selected.isEmpty()) c.muted else c.danger)
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = c.text) } },
    )
}

@Composable
private fun StorageRow(label: String, bytes: Long) {
    val c = Recall.colors
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(end = 12.dp))
        Text(formatBytes(bytes), style = MaterialTheme.typography.titleSmall, color = c.text)
    }
}

@Composable
private fun RuleBlock(content: @Composable () -> Unit) {
    Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
}

@Composable
private fun CleanupToggle(title: String, detail: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val c = Recall.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.text)
            Spacer(Modifier.height(2.dp))
            Text(detail, fontSize = 12.sp, lineHeight = 17.sp, color = c.muted)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun DaysChoice(options: List<Int>, selected: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    val c = Recall.colors
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { days ->
            FilterChip(
                selected = selected == days, enabled = enabled, onClick = { onChange(days) },
                label = { Text("After $days day${if (days == 1) "" else "s"}", fontSize = 12.sp) },
                shape = RoundedCornerShape(20.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = c.surface, labelColor = c.muted,
                    selectedContainerColor = c.accentSoft, selectedLabelColor = c.accent,
                ),
            )
        }
    }
}
