package app.recall.pods.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import app.recall.pods.ai.Accelerator
import app.recall.pods.ai.Compatibility
import app.recall.pods.ai.DeviceProfiler
import app.recall.pods.ai.ModelCatalog
import app.recall.pods.ai.ModelSpec
import app.recall.pods.ai.RuntimeKind
import app.recall.pods.ai.ServerCheck
import app.recall.pods.ai.ServerPolicy
import app.recall.pods.model.Show
import kotlinx.coroutines.launch

/**
 * Full-screen local AI provider & model hub: lets users pick between Android AICore (Gemini Nano),
 * LiteRT-LM models (Google Gemma 4, IBM Granite, imported `.litertlm`), or a Local OpenAI-compatible
 * server (Ollama, LM Studio, Termux PrismML Bonsai `llama-server`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiModelsDialog(vm: AppViewModel, onClose: () -> Unit) {
    val c = Recall.colors
    val facts = vm.deviceFacts
    val tier = DeviceProfiler.classifyTier(facts)
    val settings = vm.aiSettings

    var localUrl by remember(settings.localBaseUrl) { mutableStateOf(settings.localBaseUrl) }
    var localModel by remember(settings.localModelName) { mutableStateOf(settings.localModelName) }
    var localFastModel by remember(settings.localFastModelName) { mutableStateOf(settings.localFastModelName) }
    // A saved key is offered again only together with the address it was entered for.
    val savedKeyUsable = settings.localApiKey.isNotBlank() && settings.localApiKeyOrigin.isNotBlank()
    var localKey by remember(settings.localApiKey, settings.localApiKeyOrigin) { mutableStateOf(if (savedKeyUsable) settings.localApiKey else "") }
    var keyOrigin by remember(settings.localApiKeyOrigin) { mutableStateOf(if (savedKeyUsable) settings.localApiKeyOrigin else "") }
    val urlCheck = ServerPolicy.check(localUrl)
    val urlOrigin = ServerPolicy.originOf(localUrl)
    val keyProblem = ServerPolicy.problem(localUrl, localKey, keyOrigin)
    var hfToken by remember(settings.hfToken) { mutableStateOf(settings.hfToken) }

    var advanced by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showServer: () -> Unit = { scope.launch { listState.animateScrollToItem(1 + vm.catalog.size) } }
    // Results from one address must not be offered for another.
    DisposableEffect(Unit) { onDispose { vm.clearLocalServer() } }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.accent, unfocusedBorderColor = c.border,
        focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
        cursorColor = c.accent, focusedLabelColor = c.accent, unfocusedLabelColor = c.muted,
    )

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val lightBars = !isSystemInDarkTheme()
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { w ->
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = lightBars; isAppearanceLightNavigationBars = lightBars
                }
            }
        }
        Surface(Modifier.fillMaxSize(), color = c.bg) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BackLink("Back", onClose, Modifier.padding(start = 4.dp))
                }
                Hairline()
                LazyColumn(Modifier.weight(1f).fillMaxWidth().imePadding(), state = listState, contentPadding = PaddingValues(20.dp)) {
                    item {
                        Text("AI models", style = MaterialTheme.typography.headlineMedium, color = c.text, modifier = Modifier.semantics { heading() })
                        Spacer(Modifier.height(6.dp))
                        Text("Downloaded models and system AI run on this phone. A model server runs wherever you host it.",
                            style = MaterialTheme.typography.bodyMedium, color = c.muted)
                        Spacer(Modifier.height(16.dp))
                        SelectedModelCard(vm, onConfigure = showServer)
                        NotificationOption()
                        Spacer(Modifier.height(22.dp))
                        Eyebrow("All models and providers")
                        Spacer(Modifier.height(10.dp))
                    }

                    items(vm.catalog, key = { it.id }) { spec ->
                        ModelCatalogRow(spec, vm, onConfigure = showServer)
                        Spacer(Modifier.height(12.dp))
                    }

                    item {
                        Spacer(Modifier.height(6.dp))
                        RecallCard {
                            Eyebrow("Your own model server")
                            Spacer(Modifier.height(8.dp))
                            Text("Connect to a model server you run, such as Ollama or LM Studio on your computer. Enter its address, for example http://192.168.1.20:11434. The phone must be able to reach it.",
                                fontSize = 12.sp, lineHeight = 18.sp, color = c.muted)
                            Spacer(Modifier.height(4.dp))
                            Text("Plain http:// works only for this phone and your home network; other servers need https://. An API key needs https://, unless the server runs on this phone. Changing the address clears the key.",
                                fontSize = 12.sp, lineHeight = 18.sp, color = c.muted)
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = localUrl, modifier = Modifier.fillMaxWidth(), singleLine = true,
                                onValueChange = {
                                    localUrl = it; vm.clearLocalServer()
                                    // The key belongs to one address: a different or invalid address drops it.
                                    if (ServerPolicy.originOf(it) != keyOrigin) { localKey = ""; keyOrigin = "" }
                                },
                                label = { Text("Server address") }, placeholder = { Text("http://192.168.1.20:11434") }, colors = fieldColors,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            )
                            (urlCheck as? ServerCheck.Blocked)?.takeIf { localUrl.isNotBlank() }?.let {
                                Spacer(Modifier.height(4.dp))
                                Text(it.reason, fontSize = 12.sp, color = c.ochre)
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = localKey, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = urlOrigin.isNotEmpty(),
                                onValueChange = { localKey = it; keyOrigin = if (it.isBlank()) "" else urlOrigin; vm.clearLocalServer() },
                                label = { Text("API key (optional)") }, colors = fieldColors,
                                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            )
                            val keyNote = keyProblem?.takeIf { localKey.isNotBlank() }
                                ?: "Your saved API key needs to be entered again.".takeIf { settings.localApiKey.isNotBlank() && !savedKeyUsable && localKey.isBlank() }
                            keyNote?.let {
                                Spacer(Modifier.height(4.dp))
                                Text(it, fontSize = 12.sp, color = c.ochre)
                            }
                            Spacer(Modifier.height(10.dp))
                            QuietButton(if (vm.checkingLocalServer) "Connecting…" else "Fetch models", { vm.probeLocalServer(localUrl, localKey, keyOrigin) },
                                icon = Icons.Default.Refresh, enabled = !vm.checkingLocalServer && keyProblem == null)
                            vm.localServerError?.let {
                                Spacer(Modifier.height(6.dp))
                                Text(it, fontSize = 12.sp, color = c.ochre)
                            }
                            if (vm.localServerModels.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text("Model for answers and summaries", fontSize = 12.sp, color = c.muted)
                                Spacer(Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    vm.localServerModels.forEach { name ->
                                        FilterChip(
                                            selected = localModel == name,
                                            onClick = { localModel = name },
                                            label = { Text(name, fontSize = 11.sp) },
                                            shape = RoundedCornerShape(20.dp),
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = c.surface, labelColor = c.muted,
                                                selectedContainerColor = c.accentSoft, selectedLabelColor = c.accent,
                                            ),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text("Faster model for small steps (optional)", fontSize = 12.sp, color = c.muted)
                                Spacer(Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = localFastModel.isBlank(),
                                        onClick = { localFastModel = "" },
                                        label = { Text("Same as main", fontSize = 11.sp) },
                                        shape = RoundedCornerShape(20.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = c.surface, labelColor = c.muted,
                                            selectedContainerColor = c.accentSoft, selectedLabelColor = c.accent,
                                        ),
                                    )
                                    vm.localServerModels.forEach { name ->
                                        FilterChip(
                                            selected = localFastModel == name,
                                            onClick = { localFastModel = name },
                                            label = { Text(name, fontSize = 11.sp) },
                                            shape = RoundedCornerShape(20.dp),
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = c.surface, labelColor = c.muted,
                                                selectedContainerColor = c.accentSoft, selectedLabelColor = c.accent,
                                            ),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = localModel, onValueChange = { localModel = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("Model name") }, placeholder = { Text("granite4.2:8b") }, colors = fieldColors,
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = localFastModel, onValueChange = { localFastModel = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("Faster model name (optional)") }, placeholder = { Text("granite4.2:3b") }, colors = fieldColors,
                            )
                            Spacer(Modifier.height(10.dp))
                            PrimaryButton("Save and use this server", {
                                vm.updateAiSettings(
                                    settings.copy(
                                        selectedModelId = ModelCatalog.LOCAL_HTTP_ID,
                                        localBaseUrl = localUrl.trim(),
                                        localModelName = localModel.trim(),
                                        localFastModelName = localFastModel.trim(),
                                        localApiKey = localKey.trim(),
                                        localApiKeyOrigin = if (localKey.isBlank()) "" else keyOrigin,
                                    ),
                                )
                                scope.launch { listState.animateScrollToItem(0) }
                            }, enabled = keyProblem == null && localModel.isNotBlank())
                        }
                        Spacer(Modifier.height(14.dp))
                        QuietButton(if (advanced) "Hide advanced settings" else "Advanced settings", { advanced = !advanced })
                        Spacer(Modifier.height(10.dp))
                        if (advanced) RecallCard {
                            Eyebrow("This phone")
                            Spacer(Modifier.height(8.dp))
                            Text("${tier.label} · ${"%.1f".format(facts.totalRamMb / 1024.0)} GB RAM · ${facts.primaryAbi} · " +
                                "${formatBytes(facts.freeDiskMb * 1024L * 1024L)} free", fontSize = 12.sp, color = c.muted)
                            Spacer(Modifier.height(10.dp))
                            QuietButton("Check again", { vm.refreshAiState() }, icon = Icons.Default.Refresh)
                            Spacer(Modifier.height(18.dp))
                            Eyebrow("Hardware acceleration")
                            Spacer(Modifier.height(8.dp))
                            Text("Auto picks the safest accelerator for your device and falls back to CPU automatically if a GPU/NPU driver crashes.",
                                fontSize = 12.sp, lineHeight = 18.sp, color = c.muted)
                            Spacer(Modifier.height(10.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Accelerator.entries.forEach { acc ->
                                    FilterChip(
                                        selected = settings.accelerator == acc,
                                        onClick = { vm.updateAiSettings(settings.copy(accelerator = acc)) },
                                        label = { Text(acc.label, fontSize = 12.sp) },
                                        shape = RoundedCornerShape(20.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = c.surface, labelColor = c.muted,
                                            selectedContainerColor = c.accentSoft, selectedLabelColor = c.accent,
                                        ),
                                    )
                                }
                            }
                            if (vm.crashGuardFailed.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text("Turned off after a failed start: ${vm.crashGuardFailed.joinToString()}", fontSize = 12.sp, color = c.ochre)
                                Spacer(Modifier.height(6.dp))
                                QuietButton("Allow them again", { vm.resetCrashGuard() })
                            }
                            Spacer(Modifier.height(14.dp))
                            Hairline()
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = hfToken, onValueChange = { hfToken = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("Hugging Face token (optional)") }, colors = fieldColors,
                                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            )
                            Spacer(Modifier.height(8.dp))
                            QuietButton("Save token", { vm.updateAiSettings(settings.copy(hfToken = hfToken.trim())) }, enabled = hfToken.trim() != settings.hfToken)
                        }
                    }
                }
            }
        }
    }
}

/** Asks for notification access only when the listener wants to see model download progress. */
@Composable
private fun NotificationOption() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val c = Recall.colors
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) }
    var declined by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; declined = !it }
    if (granted) return
    Spacer(Modifier.height(12.dp))
    Text("Model downloads keep running in the background. A notification can show their progress.", fontSize = 12.sp, color = c.muted)
    Spacer(Modifier.height(8.dp))
    if (declined) {
        Text("Notifications are off. Downloads still work, and you can turn notifications on in Android settings.", fontSize = 12.sp, color = c.muted)
    } else {
        QuietButton("Show download notifications", { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) })
    }
}

/** The current choice and its next step, before the list of alternatives. */
@Composable
private fun SelectedModelCard(vm: AppViewModel, onConfigure: () -> Unit) {
    val c = Recall.colors
    val spec = vm.activeModel
    val ui = vm.modelUi(spec)
    RecallCard(hero = true) {
        Eyebrow(ui.label ?: "Selected", color = c.accent, dot = true)
        Spacer(Modifier.height(8.dp))
        Text(spec.displayName, style = MaterialTheme.typography.headlineSmall, color = c.text)
        ui.note?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, fontSize = 13.sp, lineHeight = 19.sp, color = c.muted)
        }
        Spacer(Modifier.height(12.dp))
        ModelActions(spec, ui.copy(secondary = null), vm, onConfigure) {
            if (ui.primary != ModelAction.IMPORT) ImportButton(vm)
            if (ui.primary != ModelAction.CONFIGURE) QuietButton("Use my own server", onConfigure)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCatalogRow(spec: ModelSpec, vm: AppViewModel, onConfigure: () -> Unit) {
    val c = Recall.colors
    val selected = vm.activeModel.id == spec.id
    val ui = vm.modelUi(spec)
    val compatibility = DeviceProfiler.assess(vm.deviceFacts, spec, vm.aiCoreAvailable, vm.aiCoreSupported)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(9.dp),
        color = if (selected) c.hero else c.surface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) c.accent else c.border),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(spec.provider, fontSize = 11.sp, color = c.accent, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(spec.displayName, fontFamily = Serif, fontSize = 19.sp, color = c.text)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ui.label?.let { Tag(it, strong = true, icon = Icons.Default.Check) }
                if (spec.runtime != RuntimeKind.LOCAL_HTTP) Tag(compatibility.label, strong = compatibility == Compatibility.RECOMMENDED)
                if (spec.sizeBytes > 0L) Tag(formatBytes(spec.sizeBytes))
                if (spec.id in vm.installedModels) Tag("On phone")
            }
            if (spec.notes.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(spec.notes, fontSize = 12.sp, lineHeight = 18.sp, color = c.muted)
            }
            ui.note?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, fontSize = 12.sp, lineHeight = 18.sp, color = if (compatibility == Compatibility.LOW_RAM) c.ochre else c.muted)
            }
            if (spec.licenseUrl.isNotBlank()) LicenseLink(spec.licenseName, spec.licenseUrl)
            Spacer(Modifier.height(10.dp))
            ModelActions(spec, ui, vm, onConfigure)
        }
    }
}

@Composable
private fun ImportButton(vm: AppViewModel, primary: Boolean = false) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importModel(uri) }
    val open = { launcher.launch(arrayOf("*/*")) }
    if (primary) PrimaryButton("Import a model file", open, icon = Icons.Default.FileOpen, enabled = !vm.importingModel)
    else QuietButton("Import a model file", open, icon = Icons.Default.FileOpen, enabled = !vm.importingModel)
}

/** Draws what [modelUi] decided, for Ask and for the model list. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ModelActions(spec: ModelSpec, ui: ModelUi, vm: AppViewModel, onConfigure: () -> Unit, others: @Composable () -> Unit = {}) {
    val c = Recall.colors
    var confirmDelete by rememberSaveable(spec.id) { mutableStateOf(false) }
    if (ui.progress) {
        val p = vm.modelProgress?.takeIf { ui.primary == ModelAction.PAUSE }
        if (p != null) {
            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = c.accent, trackColor = c.border, drawStopIndicator = {})
            Spacer(Modifier.height(6.dp))
            Text(if (vm.modelTotalBytes > 0L) "${formatBytes(vm.modelDownloadedBytes)} of ${formatBytes(vm.modelTotalBytes)}" else "Starting…",
                fontSize = 12.sp, color = c.muted)
        } else LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.accent, trackColor = c.border)
        Spacer(Modifier.height(10.dp))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (ui.primary) {
            ModelAction.USE -> PrimaryButton("Use", { vm.selectModel(spec.id) })
            ModelAction.DOWNLOAD -> PrimaryButton(
                if (spec.sizeBytes > 0L) "Download ${formatBytes(spec.sizeBytes)}" else "Download",
                { vm.selectModel(spec.id); vm.downloadModel(spec) }, icon = Icons.Default.Download,
            )
            ModelAction.SETUP_SYSTEM -> PrimaryButton("Set up system AI", { vm.selectModel(spec.id); vm.downloadModel(spec) })
            ModelAction.IMPORT -> ImportButton(vm, primary = true)
            ModelAction.CONFIGURE -> PrimaryButton(if (spec.id == vm.activeModel.id) "Change server" else "Set up a server", onConfigure)
            ModelAction.PAUSE -> QuietButton("Pause", { vm.cancelModelDownload() })
            ModelAction.DOWNLOAD_SETTINGS -> QuietButton("Download settings", { vm.openDownloadSettings() })
            ModelAction.DELETE, null -> {}
        }
        if (ui.secondary == ModelAction.DELETE) QuietButton("Delete", { confirmDelete = true }, icon = Icons.Default.Delete, color = c.danger)
        if (ui.secondary == ModelAction.DOWNLOAD_SETTINGS) QuietButton("Download settings", { vm.openDownloadSettings() })
        others()
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        containerColor = c.surface,
        title = { Text("Delete ${spec.displayName}?", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Text((if (spec.sizeBytes > 0L) "This frees ${formatBytes(spec.sizeBytes)} on this phone. " else "The model file is deleted from this phone. ") +
                if (spec.downloadUrl != null) "You can download it again later." else "To use it again you will need to import the file.", color = c.muted)
        },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteModel(spec) }) { Text("Delete", color = c.danger) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = c.text) } },
    )
}

@Composable
private fun LicenseLink(name: String, url: String) {
    val c = Recall.colors
    val uriHandler = LocalUriHandler.current
    TextButton(
        contentPadding = PaddingValues(horizontal = 2.dp),
        onClick = {
            runCatching { uriHandler.openUri(url) }
        }
    ) {
        Text(
            text = "Read the $name license",
            fontSize = 12.sp,
            color = c.accent
        )
    }
}
