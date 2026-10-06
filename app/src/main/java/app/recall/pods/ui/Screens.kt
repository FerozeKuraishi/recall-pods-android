package app.recall.pods.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.recall.pods.ai.Answer
import app.recall.pods.model.Candidate
import app.recall.pods.model.Episode
import app.recall.pods.model.Show
import coil3.compose.AsyncImage
import java.text.DateFormat
import java.util.Date

private fun fmtDate(ts: Long) = if (ts <= 0) "" else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ts))
private fun fmtDur(s: Int) = when { s <= 0 -> ""; s >= 3600 -> "${s / 3600} h ${s % 3600 / 60} min"; else -> "${s / 60} min" }
fun fmtClock(ms: Long): String { val s = ms / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

@Composable
fun Art(url: String?, size: Int = 56) {
    AsyncImage(
        model = url, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = Modifier.size(size.dp).then(Modifier),
    )
}

// ---- Latest -------------------------------------------------------------------------------------

@Composable
fun LatestScreen(vm: AppViewModel, player: PlayerState, onOpen: (Episode) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Latest", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            FilledTonalButton(onClick = { vm.refresh() }, enabled = vm.busy == null) { Icon(Icons.Default.Replay, null); Spacer(Modifier.width(6.dp)); Text("Check now") }
        }
        if (vm.inbox.isEmpty()) {
            Empty("Nothing here yet", "Subscribe to a podcast from the Add tab. The newest episodes appear here and download automatically.")
        } else LazyColumn(Modifier.fillMaxSize()) {
            items(vm.inbox, key = { it.id }) { ep ->
                EpisodeRow(ep, vm.showTitle(ep.showId), player, vm, onOpen)
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun EpisodeRow(ep: Episode, showTitle: String, player: PlayerState, vm: AppViewModel, onOpen: (Episode) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onOpen(ep) }.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(ep.artUrl ?: vm.shows.firstOrNull { it.id == ep.showId }?.artUrl, 56)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ep.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(
                listOf(showTitle, fmtDate(ep.pubTs), fmtDur(ep.durationS)).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val status = buildList {
                if (ep.downloaded) add("On phone") else add("Not downloaded")
                if (ep.played) add("Played")
                if (ep.kept) add("Kept")
            }.joinToString(" · ")
            Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = { vm.toggleKept(ep) }) {
            Icon(if (ep.kept) Icons.Default.PushPin else Icons.Outlined.PushPin, "Keep")
        }
        IconButton(onClick = { player.play(ep, showTitle) }) { Icon(Icons.Default.PlayArrow, "Play") }
    }
}

// ---- Episode detail ------------------------------------------------------------------------------

@Composable
fun EpisodeDialog(ep: Episode, vm: AppViewModel, player: PlayerState, onClose: () -> Unit) {
    val live = vm.store.episode(ep.id) ?: ep
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        title = { Text(live.title, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        text = {
            LazyColumn {
                item {
                    Text(listOf(vm.showTitle(live.showId), fmtDate(live.pubTs), fmtDur(live.durationS)).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { player.play(live, vm.showTitle(live.showId)); onClose() }) { Icon(Icons.Default.PlayArrow, null); Text(if (live.downloaded) "Play" else "Stream") }
                        if (!live.downloaded) OutlinedButton(onClick = { vm.download(live) }) { Icon(Icons.Default.Download, null); Text("Download") }
                        else OutlinedButton(onClick = { vm.removeDownload(live) }) { Icon(Icons.Default.Delete, null); Text("Remove") }
                    }
                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.toggleKept(live) }) { Text(if (live.kept) "Unpin" else "Keep (never delete)") }
                        TextButton(onClick = { vm.markPlayed(live, !live.played) }) { Text(if (live.played) "Mark unplayed" else "Mark played") }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text("Summary", style = MaterialTheme.typography.titleSmall)
                    when {
                        live.summary != null -> Text(live.summary!!)
                        vm.summarizing == live.id -> Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Writing on your phone…") }
                        !vm.modelReady -> Text("Download the on-device model in the Ask tab to summarize.", style = MaterialTheme.typography.bodySmall)
                        else -> FilledTonalButton(onClick = { vm.summarize(live) }) { Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text("Summarize on device") }
                    }
                    if (live.summary == null && vm.modelReady) Text(
                        if (live.hasTranscript) "From the transcript or show notes." else "From the title and description.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text("Show notes", style = MaterialTheme.typography.titleSmall)
                    Text(live.description.ifBlank { "None provided." }.take(2500))
                }
            }
        },
    )
}

// ---- Shows ----------------------------------------------------------------------------------------

@Composable
fun ShowsScreen(vm: AppViewModel, onOpen: (Show) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text("Subscriptions", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(16.dp, 12.dp))
        if (vm.shows.isEmpty()) Empty("No subscriptions", "Use the Add tab to find a podcast by name or link.")
        else LazyColumn {
            items(vm.shows, key = { it.id }) { s ->
                Row(Modifier.fillMaxWidth().clickable { onOpen(s) }.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Art(s.artUrl, 56); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Keeps latest ${s.keepLatest}" + if (s.autoDelete) " · auto-delete" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun ShowDetail(show: Show, vm: AppViewModel, player: PlayerState, onBack: () -> Unit, onOpen: (Episode) -> Unit) {
    val eps = vm.store.episodes(show.id)
    var keep by remember(show.id, show.keepLatest) { mutableIntStateOf(show.keepLatest) }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
            Text(show.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        Card(Modifier.fillMaxWidth().padding(16.dp, 4.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("Keep the latest $keep episode${if (keep == 1) "" else "s"} on this phone", style = MaterialTheme.typography.titleSmall)
                Slider(value = keep.toFloat(), onValueChange = { keep = it.toInt() }, valueRange = 1f..10f, steps = 8,
                    onValueChangeFinished = { vm.setPolicy(show, keep, show.autoDelete) })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Delete automatically", style = MaterialTheme.typography.titleSmall)
                        Text("Played episodes after a day, and ones older than the latest $keep. Pinned episodes are never deleted.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = show.autoDelete, onCheckedChange = { vm.setPolicy(show, keep, it) })
                }
                TextButton(onClick = { confirm = true }) { Text("Unsubscribe and delete downloads") }
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(eps, key = { it.id }) { ep -> EpisodeRow(ep, show.title, player, vm, onOpen); HorizontalDivider() }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Unsubscribe from ${show.title}?") },
        text = { Text("Its downloaded episodes are deleted from this phone.") },
        confirmButton = { TextButton(onClick = { confirm = false; vm.unsubscribe(show); onBack() }) { Text("Unsubscribe") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

// ---- Add -------------------------------------------------------------------------------------------

@Composable
fun AddScreen(vm: AppViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Add a podcast", style = MaterialTheme.typography.headlineMedium)
        Text("Type a name, paste a link (Apple Podcasts, a website, an RSS feed), or describe it.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Name, link or description") },
            trailingIcon = { IconButton(onClick = { vm.search(query) }) { Icon(Icons.Default.Search, "Search") } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { vm.search(query) }),
        )
        Spacer(Modifier.height(8.dp))
        if (vm.searching) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (vm.searchedOnce && !vm.searching && vm.candidates.isEmpty()) {
            Text("No open podcast feed found. Some shows are exclusive to one app and have no public feed.", color = MaterialTheme.colorScheme.error)
        }
        LazyColumn {
            items(vm.candidates, key = { it.feedUrl }) { c -> CandidateRow(c, vm); HorizontalDivider() }
        }
    }
}

@Composable
private fun CandidateRow(c: Candidate, vm: AppViewModel) {
    val subscribed = vm.shows.any { it.feedUrl == c.feedUrl }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(c.artUrl, 56); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(c.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(c.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (subscribed) Icon(Icons.Default.CheckCircle, "Subscribed", tint = MaterialTheme.colorScheme.primary)
        else FilledTonalButton(onClick = { vm.subscribe(c) }, enabled = vm.busy == null) { Text("Subscribe") }
    }
}

// ---- Ask -------------------------------------------------------------------------------------------

@Composable
fun AskScreen(vm: AppViewModel, player: PlayerState) {
    var q by rememberSaveable { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text("Ask", style = MaterialTheme.typography.headlineMedium)
            Text("Answers come from the episodes on this phone, written by an AI model that runs on this phone.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            ModelCard(vm)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value = q, onValueChange = { q = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Ask about your episodes") }, enabled = vm.modelReady, minLines = 2)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { vm.ask(q) }, enabled = vm.modelReady && !vm.aiBusy && q.isNotBlank()) { Text("Ask") }
            if (vm.aiBusy) { Spacer(Modifier.height(12.dp)); Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Thinking on your phone…") } }
        }
        vm.answer?.let { a -> item { AnswerCard(a, vm, player) } }
    }
}

@Composable
private fun ModelCard(vm: AppViewModel) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            if (vm.modelReady) Text("On-device model ready (Gemma 4 E2B)", style = MaterialTheme.typography.titleSmall)
            else {
                Text("On-device model needed", style = MaterialTheme.typography.titleSmall)
                Text("A one-time 2.6 GB download. After that, summaries and answers never leave your phone. Use Wi-Fi.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                val p = vm.modelProgress
                if (p == null) Button(onClick = { vm.downloadModel() }) { Icon(Icons.Default.Download, null); Spacer(Modifier.width(6.dp)); Text("Download model") }
                else { LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth()); Text("${(p * 100).toInt()}%") }
            }
        }
    }
}

@Composable
private fun AnswerCard(a: Answer, vm: AppViewModel, player: PlayerState) {
    Card(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(a.text)
            if (a.sources.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("Sources — check them, a small model can be wrong", style = MaterialTheme.typography.labelMedium)
                a.sources.forEach { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                        Text("[${s.number}]", style = MaterialTheme.typography.labelLarge); Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.episode.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.text.take(160) + "…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { player.play(s.episode, vm.showTitle(s.episode.showId)); if (s.startS > 0) player.seekTo((s.startS * 1000).toLong()) }) { Icon(Icons.Default.PlayArrow, "Play from here") }
                    }
                }
            }
        }
    }
}

// ---- shared ----------------------------------------------------------------------------------------

@Composable
fun Empty(title: String, body: String) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleLarge); Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MiniPlayer(player: PlayerState) {
    if (player.title.isBlank()) return
    Card(Modifier.fillMaxWidth().padding(8.dp, 4.dp), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(12.dp, 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(player.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text(player.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { player.seekBy(-15_000) }) { Icon(Icons.Default.Replay10, "Back 15 seconds") }
                IconButton(onClick = { player.toggle() }) { Icon(if (player.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (player.isPlaying) "Pause" else "Play") }
                IconButton(onClick = { player.seekBy(30_000) }) { Icon(Icons.Default.Forward30, "Forward 30 seconds") }
            }
            if (player.durationMs > 0) {
                Slider(value = player.positionMs.toFloat().coerceAtMost(player.durationMs.toFloat()), onValueChange = { player.seekTo(it.toLong()) }, valueRange = 0f..player.durationMs.toFloat())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(fmtClock(player.positionMs), style = MaterialTheme.typography.labelSmall); Text(fmtClock(player.durationMs), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
