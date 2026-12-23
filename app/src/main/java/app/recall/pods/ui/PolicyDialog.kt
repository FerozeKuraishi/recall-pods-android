package app.recall.pods.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import app.recall.pods.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The few Markdown forms used by docs/legal/privacy-policy.md, which is bundled as an asset. */
internal sealed interface PolicyLine {
    data class Heading(val text: String, val level: Int) : PolicyLine
    data class Bullet(val text: String) : PolicyLine
    data class Paragraph(val text: String) : PolicyLine
}

internal fun parsePolicy(markdown: String): List<PolicyLine> {
    val lines = markdown.replace("\r\n", "\n").lines()
    val result = mutableListOf<PolicyLine>()
    val paragraph = StringBuilder()
    fun endParagraph() {
        if (paragraph.isNotEmpty()) result += PolicyLine.Paragraph(paragraph.toString())
        paragraph.clear()
    }
    for (raw in lines) {
        val line = raw.trim()
        when {
            line.isEmpty() -> endParagraph()
            line.startsWith("# ") -> { endParagraph(); result += PolicyLine.Heading(line.drop(2).trim(), 1) }
            line.startsWith("## ") -> { endParagraph(); result += PolicyLine.Heading(line.drop(3).trim(), 2) }
            line.startsWith("- ") -> { endParagraph(); result += PolicyLine.Bullet(line.drop(2).trim()) }
            else -> { if (paragraph.isNotEmpty()) paragraph.append(' '); paragraph.append(line) }
        }
    }
    endParagraph()
    return result
}

@Composable
internal fun PolicyDialog(onClose: () -> Unit) {
    val c = Recall.colors
    val context = LocalContext.current
    val lines by produceState<List<PolicyLine>?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("privacy-policy.md").bufferedReader().use { it.readText() }
            }.map(::parsePolicy).getOrDefault(emptyList())
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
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
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.clip(RoundedCornerShape(4.dp)).clickable(role = Role.Button, onClick = onClose).heightIn(min = 48.dp).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(16.dp), tint = c.muted)
                        Spacer(Modifier.width(8.dp))
                        Text("Back", fontSize = 12.sp, color = c.muted)
                    }
                }
                Hairline()
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val policy = lines
                    if (policy.isNullOrEmpty()) item {
                        Text(if (policy == null) "Loading…" else "The privacy policy could not be opened.",
                            style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    } else items(policy) { PolicyText(it) }
                }
            }
        }
    }
}

@Composable
private fun PolicyText(line: PolicyLine) {
    val c = Recall.colors
    when (line) {
        is PolicyLine.Heading -> Text(
            line.text, color = c.text,
            style = if (line.level == 1) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = if (line.level == 1) 0.dp else 12.dp).semantics { heading() },
        )
        is PolicyLine.Bullet -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("•", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.clearAndSetSemantics {})
            Text(line.text, style = MaterialTheme.typography.bodyMedium, color = c.muted)
        }
        is PolicyLine.Paragraph -> Text(line.text, style = MaterialTheme.typography.bodyMedium, color = c.muted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AboutCard(onEmailLogs: () -> Unit = {}) {
    var open by rememberSaveable { mutableStateOf(false) }
    RecallCard(Modifier.padding(horizontal = 16.dp)) {
        Eyebrow("About")
        Spacer(Modifier.height(8.dp))
        Text("Recall Pods ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall, color = Recall.colors.text)
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton("Privacy policy", { open = true })
            QuietButton("Email logs", onEmailLogs)
        }
    }
    if (open) PolicyDialog { open = false }
}
