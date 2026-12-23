package app.recall.pods.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import app.recall.pods.BuildConfig
import app.recall.pods.diag.AppLogs

/** Lets the listener review/copy diagnostic logs or open an email draft with them. */
@Composable
internal fun LogReportDialog(onHandedOff: () -> Unit = {}, onClose: () -> Unit) {
    val c = Recall.colors
    val context = LocalContext.current
    var note by rememberSaveable { mutableStateOf("") }
    var sent by rememberSaveable { mutableStateOf(false) }
    var copied by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun copyLogs() {
        val (subject, body) = AppLogs.buildReport(context, note)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Recall Pods logs", "$subject\n\n$body"))
        copied = true
        error = null
    }

    fun openEmail() {
        error = null
        try {
            AppLogs.openEmail(context, note)
            onHandedOff()
            sent = true
        } catch (_: ActivityNotFoundException) {
            error = "No email app is set up on this phone. Use Copy logs and email ${BuildConfig.AI_REPORT_EMAIL}."
        } catch (_: Exception) {
            error = "Could not open an email draft. Use Copy logs and email ${BuildConfig.AI_REPORT_EMAIL}."
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.imePadding(),
        properties = DialogProperties(decorFitsSystemWindows = false),
        containerColor = c.surface,
        title = { Text("Email diagnostic logs", style = MaterialTheme.typography.headlineSmall, color = c.text) },
        text = {
            if (sent) {
                Text("Your email app was opened with the diagnostic logs.", color = c.muted)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "This prepares an email draft with device and app details, your active AI model name, recent error messages and crash details. " +
                                "Your subscriptions, questions, transcripts and keys are not included.",
                            fontSize = 13.sp,
                            color = c.muted,
                        )
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("What were you doing? (optional)") },
                            colors = recallFieldColors(),
                        )
                        TextButton(onClick = ::copyLogs) {
                            Text("Copy logs", color = c.accent)
                        }
                        if (copied) Text("Logs copied to clipboard.", fontSize = 12.sp, color = c.muted)
                    }
                    error?.let { Text(it, color = c.danger) }
                }
            }
        },
        confirmButton = {
            if (sent) {
                TextButton(onClick = onClose) { Text("Close", color = c.accent) }
            } else {
                TextButton(onClick = ::openEmail) { Text("Open email app", color = c.accent) }
            }
        },
        dismissButton = {
            if (!sent) {
                TextButton(onClick = onClose) { Text("Cancel", color = c.text) }
            }
        },
    )
}
