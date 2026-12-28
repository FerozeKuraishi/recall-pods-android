package app.recall.pods.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import app.recall.pods.model.Episode
import app.recall.pods.policy.EpisodePicker
import app.recall.pods.policy.PickerCandidate

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpecificEpisodesDialog(
    showTitle: String,
    episodes: List<Episode>,
    enabled: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit,
) {
    val c = Recall.colors
    val candidates = remember(episodes) {
        episodes.map { ep ->
            PickerCandidate(
                id = ep.id,
                title = ep.title,
                pubTs = ep.pubTs,
                downloaded = ep.downloaded,
                played = ep.played,
                kept = ep.kept,
                autoDownloadBlocked = ep.autoDownloadBlocked,
            )
        }
    }

    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(listOf<Long>()) }
    val selectedSet = selected.toSet()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // The dialog has its own window: match the theme's system bar icon contrast.
        val view = LocalView.current
        val lightBars = !isSystemInDarkTheme()
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { w ->
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }
        }
        Surface(Modifier.fillMaxSize(), color = c.bg) {
            Column(
                Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                BackLink("Cancel", onDismiss)
                Hairline()
                Spacer(Modifier.height(12.dp))
                Text(
                    "Pick episodes",
                    fontFamily = Serif,
                    fontSize = 26.sp,
                    color = c.text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    showTitle,
                    fontSize = 13.sp,
                    color = c.accent,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(14.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search episodes") },
                    singleLine = true,
                    colors = recallFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    QuietButton(
                        "+3 more",
                        { selected = EpisodePicker.selectNextMore(candidates, selectedSet, 3).toList() },
                        enabled = enabled,
                    )
                    QuietButton(
                        "+5 more",
                        { selected = EpisodePicker.selectNextMore(candidates, selectedSet, 5).toList() },
                        enabled = enabled,
                    )
                    if (selected.isNotEmpty()) {
                        TextButton(onClick = { selected = emptyList() }, enabled = enabled) {
                            Text("Clear", color = c.muted)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Hairline()

                val filtered = EpisodePicker.filterCandidates(candidates, query)
                if (episodes.isEmpty()) {
                    Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Top) {
                        Text(
                            "No episodes loaded for this show yet.",
                            fontSize = 13.sp,
                            color = c.muted,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                } else if (filtered.isEmpty()) {
                    Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Top) {
                        Text(
                            "No episodes match \"$query\".",
                            fontSize = 13.sp,
                            color = c.muted,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        items(filtered, key = { it.id }) { candidate ->
                            val isChecked = candidate.id in selectedSet || candidate.downloaded
                            val canToggle = enabled && !candidate.downloaded
                            val toggle: (Boolean) -> Unit = { checked ->
                                selected = if (checked) {
                                    (selectedSet + candidate.id).toList()
                                } else {
                                    (selectedSet - candidate.id).toList()
                                }
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = canToggle) { toggle(candidate.id !in selectedSet) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    enabled = canToggle,
                                    onCheckedChange = toggle,
                                    colors = CheckboxDefaults.colors(checkedColor = c.accent),
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        candidate.title,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 13.sp,
                                        color = c.text,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (candidate.downloaded) Tag("On phone", strong = true)
                                        if (candidate.played) Tag("Played")
                                        if (candidate.kept) Tag("Protected")
                                    }
                                }
                            }
                            Hairline()
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    "Picked episodes stay protected from automatic cleanup until you unprotect or remove them. Downloads follow your network setting.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = c.muted,
                )
                Spacer(Modifier.height(10.dp))
                PrimaryButton(
                    text = if (selected.isEmpty()) "Select episodes" else "Download ${selected.size} episode${if (selected.size == 1) "" else "s"}",
                    enabled = enabled && selected.isNotEmpty(),
                    onClick = { onConfirm(selected.toSet()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
