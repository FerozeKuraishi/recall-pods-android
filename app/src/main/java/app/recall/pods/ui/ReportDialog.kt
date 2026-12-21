package app.recall.pods.ui

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import app.recall.pods.BuildConfig
import app.recall.pods.ai.AiReport
import app.recall.pods.ai.AiReports
import app.recall.pods.ai.ReportReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Sends one AI response to the developer via webhook or pre-filled email draft. */
@Composable
internal fun ReportDialog(kind: String, output: String, model: String, onClose: () -> Unit) {
    val c = Recall.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val usesWebhook = AiReports.hasWebhook
    var reason by rememberSaveable { mutableStateOf<ReportReason?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var sent by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }

    fun send(chosen: ReportReason) {
        val report = AiReport(kind, chosen, note, output, model, BuildConfig.VERSION_NAME)
        error = null
        if (!usesWebhook) {
            try {
                AiReports.openEmail(context, report)
                sent = true
            } catch (_: ActivityNotFoundException) {
                error = "No email app is set up on this phone. Write to ${BuildConfig.AI_REPORT_EMAIL}."
            } catch (_: Exception) {
                error = "Could not open an email draft. Write to ${BuildConfig.AI_REPORT_EMAIL}."
            }
            return
        }
        sending = true
        scope.launch {
            try {
                AiReports.send(report)
                sent = true
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = "The report was not sent. Check your connection and try again." }
            finally { sending = false }
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        // Shrinks above the keyboard, so the buttons stay reachable while typing.
        modifier = Modifier.imePadding(),
        properties = DialogProperties(decorFitsSystemWindows = false),
        containerColor = c.surface,
        title = { Text("Report this AI response", style = MaterialTheme.typography.headlineSmall, color = c.text) },
        text = {
            if (sent) Text(
                if (usesWebhook) "Thank you. Your report was sent."
                else "Your email app was opened with the report draft.",
                color = c.muted,
            )
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (usesWebhook) {
                            "Tell the developer what is wrong. This sends the AI response, the model name, the app version and your note. " +
                                "Your question is not added, but the response may repeat parts of it."
                        } else {
                            "Tell the developer what is wrong. This opens an email draft with the AI response, the model name, the app version and your note " +
                                "so you can review and send it. Your question is not added, but the response may repeat parts of it."
                        },
                        fontSize = 13.sp,
                        color = c.muted,
                    )
                    Column(Modifier.selectableGroup()) {
                        ReportReason.entries.forEach { r -> ReasonRow(r.label, reason == r, !sending) { reason = r } }
                    }
                    OutlinedTextField(
                        value = note, onValueChange = { note = it }, modifier = Modifier.fillMaxWidth(), enabled = !sending,
                        label = { Text("Anything else? (optional)") }, colors = recallFieldColors(),
                    )
                }
                // Outside the scrolling part, so it is always visible.
                error?.let { Text(it, color = c.danger) }
            }
        },
        confirmButton = {
            val chosen = reason
            if (sent) TextButton(onClick = onClose) { Text("Close", color = c.accent) }
            else TextButton(onClick = { chosen?.let(::send) }, enabled = !sending && chosen != null) {
                val label = when {
                    sending -> "Sending…"
                    usesWebhook -> "Send report"
                    else -> "Open email report"
                }
                Text(label, color = if (sending || chosen == null) c.muted else c.accent)
            }
        },
        dismissButton = { if (!sent) TextButton(onClick = onClose) { Text("Cancel", color = c.text) } },
    )
}

@Composable
private fun ReasonRow(label: String, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val c = Recall.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled, colors = RadioButtonDefaults.colors(selectedColor = c.accent))
        Text(label, color = c.text)
    }
}
