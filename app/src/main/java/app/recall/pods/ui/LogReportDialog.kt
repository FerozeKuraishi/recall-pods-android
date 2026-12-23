package app.recall.pods.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import app.recall.pods.diag.AppLogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lets the listener review/copy diagnostic logs or open an email draft with them. */
@Composable
internal fun LogReportDialog(onHandedOff: () -> Unit = {}, onCleared: () -> Unit = {}, onClose: () -> Unit) {
    val c = Recall.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val address = remember { AppLogs.supportAddress() }

    var note by rememberSaveable { mutableStateOf("") }
    var loaded by rememberSaveable { mutableStateOf(false) }
    var device by rememberSaveable { mutableStateOf("") }
    var crash by rememberSaveable { mutableStateOf("") }
    var events by rememberSaveable { mutableStateOf("") }
    var drafted by rememberSaveable { mutableStateOf(false) }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(loaded) {
        if (!loaded) {
            val s = withContext(Dispatchers.IO) { AppLogs.readSource(context) }
            device = s.device
            crash = s.lastCrash.orEmpty()
            events = s.events
            loaded = true
        }
    }

    val source = AppLogs.LogSource(device, crash.ifEmpty { null }, events)
    val report = remember(device, crash, events, note) { AppLogs.composeReport(source, note) }

    fun copyLogs() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (cm == null) {
            error = "Copying isn't available here. Use Open email app instead."
            return
        }
        try {
            val clip = ClipData.newPlainText("Recall Pods logs", "${report.first}\n\n${report.second}")
            clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
            cm.setPrimaryClip(clip)
            status = "Logs copied. They are marked sensitive, so Android hides them in the copy preview."
            error = null
        } catch (_: Exception) {
            error = "Copying isn't available here. Use Open email app instead."
        }
    }

    fun openEmail() {
        error = null
        try {
            AppLogs.openEmail(context, report.first, report.second)
            onHandedOff()
            drafted = true
        } catch (_: ActivityNotFoundException) {
            error = "No email app is set up on this phone. Use Copy logs and send the report to $address."
        } catch (_: Exception) {
            error = "Could not open an email draft. Use Copy logs and send the report to $address."
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.imePadding(),
        properties = DialogProperties(decorFitsSystemWindows = false),
        containerColor = c.surface,
        title = { Text("Email diagnostic logs", style = MaterialTheme.typography.headlineSmall, color = c.text) },
        text = {
            if (!loaded) {
                Text("Preparing the report…", color = c.muted)
            } else if (drafted) {
                Text("Your email app was opened with this report. It is sent only when you send that email there.", color = c.muted)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Review the report below. It has device and app details, your active AI model name, recent error codes and crash details. " +
                                "Your subscriptions, questions, transcripts and keys are not included. Nothing leaves this phone until you send the email yourself.",
                            fontSize = 13.sp,
                            color = c.muted,
                        )
                        if (address != null) {
                            Text("To: $address", color = c.text)
                        } else {
                            Text("Support email is not set up in this build. Use Copy logs and send the report yourself.", color = c.muted)
                        }
                        if (source.isEmpty) {
                            Text("No errors have been recorded. You can still send your note with the device details.", color = c.muted)
                        }
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it.take(AppLogs.MAX_NOTE_CHARS) },
                            label = { Text("Note for the developer (optional)") },
                            supportingText = { Text("Included in the email · ${note.length}/${AppLogs.MAX_NOTE_CHARS}") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = recallFieldColors(),
                        )
                        Text("Report preview", style = MaterialTheme.typography.labelMedium, color = c.muted)
                        Text(
                            "${report.first}\n\n${report.second}",
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.text,
                            modifier = Modifier.fillMaxWidth().border(1.dp, c.border, RoundedCornerShape(6.dp)).padding(12.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = ::copyLogs) { Text("Copy logs", color = c.accent) }
                            TextButton(onClick = { confirmClear = true }, enabled = !source.isEmpty) {
                                Text("Clear saved logs", color = if (source.isEmpty) c.muted else c.danger)
                            }
                        }
                        status?.let { Text(it, fontSize = 12.sp, color = c.muted) }
                    }
                    error?.let { Text(it, color = c.danger) }
                }
            }
        },
        confirmButton = {
            if (drafted) {
                TextButton(onClick = onClose) { Text("Close", color = c.accent) }
            } else {
                TextButton(onClick = ::openEmail, enabled = loaded && address != null) {
                    Text("Open email app", color = if (loaded && address != null) c.accent else c.muted)
                }
            }
        },
        dismissButton = {
            if (!drafted) {
                TextButton(onClick = onClose) { Text("Cancel", color = c.text) }
            }
        },
    )

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = c.surface,
            title = { Text("Clear saved logs?", style = MaterialTheme.typography.headlineSmall, color = c.text) },
            text = { Text("This deletes the saved error list and the last crash report from this phone. It can't be undone.", color = c.text) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch {
                        val s = withContext(Dispatchers.IO) { AppLogs.clear(context); AppLogs.readSource(context) }
                        device = s.device
                        crash = s.lastCrash.orEmpty()
                        events = s.events
                        status = "Saved logs cleared."
                        error = null
                        onCleared()
                    }
                }) { Text("Clear", color = c.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Keep", color = c.text) }
            },
        )
    }
}
