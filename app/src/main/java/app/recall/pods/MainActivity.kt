package app.recall.pods

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.recall.pods.model.Episode
import app.recall.pods.ui.AddScreen
import app.recall.pods.ui.AppViewModel
import app.recall.pods.ui.AskScreen
import app.recall.pods.ui.EpisodeDialog
import app.recall.pods.ui.LatestScreen
import app.recall.pods.ui.MiniPlayer
import app.recall.pods.ui.ShowDetail
import app.recall.pods.ui.ShowsScreen
import app.recall.pods.ui.rememberPlayer
import app.recall.pods.work.RefreshWorker

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        RefreshWorker.schedule(this)
        setContent { RecallTheme { AppRoot(vm) } }
    }

    override fun onResume() { super.onResume(); vm.reload() }
}

@Composable
fun RecallTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    MaterialTheme(colorScheme = scheme, content = content)
}

private enum class Tab(val label: String) { Latest("Latest"), Shows("Shows"), Add("Add"), Ask("Ask") }

@Composable
fun AppRoot(vm: AppViewModel) {
    val player = rememberPlayer()
    var tab by rememberSaveable { mutableStateOf(Tab.Latest) }
    var openShow by rememberSaveable { mutableStateOf<Long?>(null) }
    var openEp by remember { mutableStateOf<Episode?>(null) }
    val snackbar = remember { SnackbarHostState() }

    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(vm.message) { vm.message?.let { snackbar.showSnackbar(it); vm.message = null } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column {
                MiniPlayer(player)
                NavigationBar {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t, onClick = { tab = t; openShow = null },
                            icon = {
                                Icon(
                                    when (t) {
                                        Tab.Latest -> Icons.Default.Inbox
                                        Tab.Shows -> Icons.Default.Subscriptions
                                        Tab.Add -> Icons.Default.Add
                                        Tab.Ask -> Icons.Default.AutoAwesome
                                    },
                                    t.label,
                                )
                            },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            vm.busy?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(16.dp, 4.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
            val show = openShow?.let { vm.store.show(it) }
            when {
                tab == Tab.Latest -> LatestScreen(vm, player) { openEp = it }
                tab == Tab.Shows && show != null -> ShowDetail(show, vm, player, onBack = { openShow = null }) { openEp = it }
                tab == Tab.Shows -> ShowsScreen(vm) { openShow = it.id }
                tab == Tab.Add -> AddScreen(vm)
                else -> AskScreen(vm, player)
            }
        }
    }
    openEp?.let { EpisodeDialog(it, vm, player) { openEp = null } }
}
