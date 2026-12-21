package app.recall.pods.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import app.recall.pods.policy.Retention

internal fun episodeSelectionLabel(count: Int): String =
    if (count == Retention.ALL_EPISODES) "All episodes" else "Latest $count episode${if (count == 1) "" else "s"}"

internal fun episodeSelectionPreview(count: Int?): String =
    when (count) {
        null -> "Enter a whole number greater than 0."
        Retention.ALL_EPISODES -> "Every episode in the feed now, plus future releases."
        1 -> "The newest episode now, plus future releases."
        else -> "Up to $count newest episodes now, plus future releases."
    }

@Composable
internal fun EpisodeSelectionDialog(
    showTitle: String,
    initialCount: Int = 3,
    confirmLabel: String = "Save and download",
    enabled: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val c = Recall.colors
    var all by rememberSaveable { mutableStateOf(initialCount == Retention.ALL_EPISODES) }
    var count by rememberSaveable { mutableStateOf(if (initialCount > 0) initialCount.toString() else "3") }
    val number = count.toIntOrNull()?.takeIf { it > 0 }
    val selectedCount = if (all) Retention.ALL_EPISODES else number
    AlertDialog(
        onDismissRequest = onDismiss,
        // Shrinks above the keyboard, so the buttons stay reachable while typing.
        modifier = Modifier.imePadding(),
        properties = DialogProperties(decorFitsSystemWindows = false),
        containerColor = c.surface,
        title = { Text("Episodes to download", style = MaterialTheme.typography.headlineSmall, color = c.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(showTitle, style = MaterialTheme.typography.titleSmall, color = c.text)
                Column(Modifier.selectableGroup()) {
                    listOf(false to "Latest episodes", true to "All available episodes").forEach { (isAll, label) ->
                        Row(
                            Modifier.fillMaxWidth().selectable(
                                selected = all == isAll, enabled = enabled, role = Role.RadioButton,
                                onClick = { all = isAll },
                            ).padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = all == isAll,
                                onClick = null,
                                enabled = enabled,
                                modifier = Modifier.padding(12.dp),
                                colors = RadioButtonDefaults.colors(selectedColor = c.accent)
                            )
                            Text(label, color = c.text)
                        }
                        if (!isAll && !all) {
                            OutlinedTextField(
                                value = count,
                                onValueChange = { count = it },
                                label = { Text("Number of latest episodes") },
                                singleLine = true,
                                enabled = enabled,
                                isError = number == null,
                                supportingText = { Text(episodeSelectionPreview(number)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                colors = recallFieldColors(),
                                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 8.dp),
                            )
                        }
                    }
                }
                if (all) {
                    Text(
                        "Every episode in the feed now, plus future releases. A full archive can use a lot of mobile data and storage.",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = c.muted,
                    )
                }
                Text(
                    "Downloads start when you confirm. Played or removed episodes are skipped. Storage cleanup rules still apply unless you exclude the show there.",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = c.muted
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = enabled && selectedCount != null,
                onClick = { selectedCount?.let(onConfirm) }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.text) } },
    )
}
