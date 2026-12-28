package app.recall.pods.ui

import android.app.Application
import android.net.Uri
import android.os.StatFs
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.recall.pods.ai.Accelerator
import app.recall.pods.ai.AiRuntime
import app.recall.pods.ai.AiSettings
import app.recall.pods.ai.Answer
import app.recall.pods.ai.Ask
import app.recall.pods.ai.BackendStatus
import app.recall.pods.ai.DeviceFacts
import app.recall.pods.ai.DeviceProfiler
import app.recall.pods.ai.Discover
import app.recall.pods.ai.InferenceStats
import app.recall.pods.ai.LocalHttpBackend
import app.recall.pods.ai.ModelCatalog
import app.recall.pods.ai.ModelOpenFailed
import app.recall.pods.ai.ModelSpec
import app.recall.pods.ai.crashGuardLabel
import app.recall.pods.ai.RuntimeKind
import app.recall.pods.ai.Summarizer
import app.recall.pods.ai.shouldDefaultToSystemAi
import app.recall.pods.data.CleanupFile
import app.recall.pods.data.MemorySaverPreferences
import app.recall.pods.data.StorageSnapshot
import app.recall.pods.data.Store
import app.recall.pods.data.Sync
import app.recall.pods.data.sameEpisode
import app.recall.pods.diag.AppLogs
import app.recall.pods.diag.ErrorText
import app.recall.pods.feed.Net
import app.recall.pods.feed.ResponseTooLarge
import app.recall.pods.model.Candidate
import app.recall.pods.model.Episode
import app.recall.pods.model.Show
import app.recall.pods.policy.DownloadPolicy
import app.recall.pods.policy.MemorySaverSettings
import app.recall.pods.policy.NetworkDecision
import app.recall.pods.policy.WifiOnlyBlocked
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.io.File
import java.util.UUID
import app.recall.pods.work.CleanupWorker
import app.recall.pods.work.ModelDownloadWorker
import app.recall.pods.work.RefreshWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(private val app: Application) : AndroidViewModel(app) {
    val store = Store.get(app)

    var shows by mutableStateOf<List<Show>>(emptyList()); private set
    var inbox by mutableStateOf<List<Episode>>(emptyList()); private set
    var openShowId by mutableStateOf<Long?>(null); private set
    var openShowEpisodes by mutableStateOf<List<Episode>>(emptyList()); private set
    var openEpisode by mutableStateOf<Episode?>(null); private set

    /** False until the first read finishes, so an empty library is never confused with a loading one. */
    var libraryLoaded by mutableStateOf(false); private set
    var libraryError by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf<String?>(null); private set
    var uiMessage by mutableStateOf<UiMessage?>(null); private set
    private val messageIds = UiMessageIds()
    var wifiOnlyDownloads by mutableStateOf(DownloadPolicy.wifiOnly(app)); private set
    var networkDecision by mutableStateOf(DownloadPolicy.decision(app)); private set
    var pendingCrashBanner by mutableStateOf(false); private set

    private fun postNotice(text: String, isError: Boolean) { uiMessage = messageIds.next(text, isError) }

    private fun postInfo(text: String) { postNotice(text, isError = false) }

    private fun postError(tag: String, event: String, text: String, error: Throwable? = null) {
        AppLogs.record(tag, event, error, ErrorText.statusOf(error))
        postNotice(text, isError = true)
    }

    fun consumeMessage(id: Long) { uiMessage = uiMessage.afterConsuming(id) }

    fun dismissCrashBanner() { pendingCrashBanner = false; viewModelScope.launch(Dispatchers.IO) { AppLogs.dismissPendingCrash(app) } }

    fun updateWifiOnlyDownloads(wifiOnly: Boolean) {
        DownloadPolicy.setWifiOnly(app, wifiOnly)
        wifiOnlyDownloads = wifiOnly
        networkDecision = DownloadPolicy.decision(app)
        RefreshWorker.schedule(app)
        viewModelScope.launch(Dispatchers.IO) { ModelDownloadWorker.reconcile(app); ModelDownloadWorker.wake(app) }
    }

    private val memoryPreferences = MemorySaverPreferences(app)
    var memorySettings by mutableStateOf(memoryPreferences.read()); private set
    var storage by mutableStateOf<StorageSnapshot?>(null); private set
    var storageLoading by mutableStateOf(false); private set
    var cleaning by mutableStateOf(false); private set
    private var storageJob: Job? = null
    private var reloadJob: Job? = null

    var candidates by mutableStateOf<List<Candidate>>(emptyList()); private set
    var searching by mutableStateOf(false); private set
    var searchedOnce by mutableStateOf(false); private set

    // ---- provider-agnostic AI state -----------------------------------------------------------

    var deviceFacts by mutableStateOf(DeviceProfiler.inspect(app)); private set
    var aiSettings by mutableStateOf(AiRuntime.settings(app)); private set
    var catalog by mutableStateOf<List<ModelSpec>>(ModelCatalog.builtIn); private set
    var activeModel by mutableStateOf(AiRuntime.activeSpec(app)); private set
    var backendStatus by mutableStateOf<BackendStatus>(BackendStatus.NeedsDownload(0L)); private set
    var aiCoreStatus by mutableStateOf<BackendStatus>(BackendStatus.Unavailable("Checking…")); private set
    val aiCoreAvailable: Boolean get() = aiCoreStatus is BackendStatus.Ready
    val aiCoreSupported: Boolean get() = aiCoreStatus !is BackendStatus.Unavailable
    var crashGuardFailed by mutableStateOf<Set<String>>(emptySet()); private set
    var lastAiStats by mutableStateOf<InferenceStats?>(null); private set

    val modelReady: Boolean get() = backendStatus is BackendStatus.Ready

    var downloadingModelId by mutableStateOf<String?>(null); private set
    var modelDownloadQueued by mutableStateOf(false); private set
    var modelVerifying by mutableStateOf(false); private set
    var modelProgress by mutableStateOf<Float?>(null); private set
    var modelDownloadedBytes by mutableStateOf(0L); private set
    var modelTotalBytes by mutableStateOf(0L); private set
    var importingModel by mutableStateOf(false); private set
    var aiCoreDownloading by mutableStateOf(false); private set
    var localServerModels by mutableStateOf<List<String>>(emptyList()); private set
    var checkingLocalServer by mutableStateOf(false); private set
    private var serverJob: Job? = null
    /** Catalog entries whose model file is on this phone. */
    var installedModels by mutableStateOf<Set<String>>(emptySet()); private set
    var localServerError by mutableStateOf<String?>(null); private set
    var partialModels by mutableStateOf<Map<String, Long>>(emptyMap()); private set
    var meteredDownloadPrompt by mutableStateOf<ModelSpec?>(null); private set
    var downloadSettingsRequest by mutableStateOf(0); private set

    var aiBusy by mutableStateOf(false); private set
    var answer by mutableStateOf<Answer?>(null); private set
    var summarizing by mutableStateOf<Long?>(null); private set
    var streamingSummary by mutableStateOf<String?>(null); private set
    /** The last failed summary: episode id and message. Cleared when another attempt starts. */
    var summaryError by mutableStateOf<Pair<Long, String>?>(null); private set

    private var lastObservedWorkState: WorkInfo.State? = null
    private var followedWorkId: UUID? = null

    private fun onNetworkChanged() {
        viewModelScope.launch(Dispatchers.Main) {
            val before = networkDecision
            networkDecision = DownloadPolicy.decision(app)
            if (before != NetworkDecision.ALLOWED && networkDecision == NetworkDecision.ALLOWED) {
                launch(Dispatchers.IO) { ModelDownloadWorker.wake(app) }
            }
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            onNetworkChanged()
        }
        override fun onLost(network: Network) {
            onNetworkChanged()
        }
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            onNetworkChanged()
        }
    }

    init {
        reload()
        refreshAiState()
        observeModelDownloads()
        runCatching {
            (app.getSystemService(ConnectivityManager::class.java))?.registerDefaultNetworkCallback(networkCallback)
        }
        viewModelScope.launch {
            val pending = withContext(Dispatchers.IO) { AppLogs.awaitStartup(); AppLogs.hasPendingCrash(app) }
            pendingCrashBanner = pending
        }
        viewModelScope.launch(Dispatchers.IO) { ModelDownloadWorker.reconcile(app); ModelDownloadWorker.wake(app) }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching {
            (app.getSystemService(ConnectivityManager::class.java))?.unregisterNetworkCallback(networkCallback)
        }
    }

    fun reload() {
        reloadJob?.cancel()
        val currentShow = openShowId
        val currentEp = openEpisode?.id
        reloadJob = viewModelScope.launch {
            var pendingCrash = false
            val snapshot = try {
                withContext(Dispatchers.IO) {
                    AppLogs.awaitStartup()
                    pendingCrash = AppLogs.hasPendingCrash(app)
                    Triple(
                        store.shows(),
                        store.inbox(),
                        Pair(
                            currentShow?.let { store.episodes(it) }.orEmpty(),
                            currentEp?.let { store.episode(it) },
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = e.message ?: "Could not read your library."
                AppLogs.record("Library", "library_load_failed", e)
                libraryError = err
                return@launch
            }
            if (!isActive) return@launch
            libraryLoaded = true
            libraryError = null
            shows = snapshot.first
            inbox = snapshot.second
            if (openShowId == currentShow) openShowEpisodes = snapshot.third.first
            if (openEpisode?.id == currentEp && snapshot.third.second != null) openEpisode = snapshot.third.second
            memorySettings = memoryPreferences.read()
            wifiOnlyDownloads = DownloadPolicy.wifiOnly(app)
            pendingCrashBanner = pendingCrash
            reloadStorage()
        }
    }

    fun selectShow(showId: Long?) {
        openShowId = showId
        clearRemoveError()
        if (showId == null) {
            openShowEpisodes = emptyList()
            return
        }
        viewModelScope.launch {
            val eps = withContext(Dispatchers.IO) { store.episodes(showId) }
            if (openShowId == showId) openShowEpisodes = eps
        }
    }

    fun openEpisodeDetail(ep: Episode?) {
        openEpisode = ep
        clearRemoveError()
        // A failure from an earlier visit is stale once you open another page.
        if (summaryError?.first != ep?.id) summaryError = null
        if (ep == null) return
        viewModelScope.launch {
            val live = withContext(Dispatchers.IO) { store.episode(ep.id) }
            if (openEpisode?.id == ep.id && live != null) openEpisode = live
        }
    }

    fun openEpisodeById(id: Long) {
        viewModelScope.launch {
            val live = withContext(Dispatchers.IO) { store.episode(id) }
            if (live != null) openEpisode = live
        }
    }

    fun reloadStorage() {
        storageJob?.cancel()
        storageLoading = true
        storageJob = viewModelScope.launch {
            try { storage = withContext(Dispatchers.IO) { Sync.storageSnapshot(app) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { storage = null; postError("Storage", "storage_check_failed", "Could not check storage. Try Refresh in Storage.", e) }
            finally { if (isActive) storageLoading = false }
        }
    }

    fun refreshAiState() {
        val fileDownloading = downloadingModelId != null
        viewModelScope.launch {
            val state = withContext(Dispatchers.IO) {
                val facts = DeviceProfiler.inspect(app)
                val aiCore = AiRuntime.aiCoreStatus(app)
                val default = ModelCatalog.findById(app, ModelCatalog.GEMMA_4_E2B_ID)
                if (shouldDefaultToSystemAi(
                        AiRuntime.settings(app),
                        systemAiReady = aiCore is BackendStatus.Ready,
                        defaultInstalled = ModelCatalog.isDownloaded(app, default),
                        defaultDownloading = fileDownloading || modelDownloadPending(),
                    )
                ) AiRuntime.switchModel(app, ModelCatalog.GEMINI_NANO_ID)
                val settings = AiRuntime.settings(app)
                val allModels = ModelCatalog.all(app)
                val spec = AiRuntime.activeSpec(app)
                val status = AiRuntime.status(app)
                val failed = AiRuntime.crashGuard(app).failedKeys().map { key ->
                    crashGuardLabel(key) { id -> allModels.firstOrNull { it.id == id }?.displayName ?: id }
                }.toSet()
                val installed = allModels.filter { it.isFileBacked && ModelCatalog.isDownloaded(app, it) }.map { it.id }.toSet()
                val partial = allModels.filter { it.isFileBacked && it.downloadUrl != null }.mapNotNull { s -> ModelCatalog.fileFor(app, s)?.let { f -> File(f.path + ".part").length().takeIf { it > 0L }?.let { s.id to it } } }.toMap()
                AiSnapshot(facts, settings, allModels, spec, status, aiCore, failed, AiRuntime.lastStats, installed, partial)
            }
            deviceFacts = state.facts
            aiSettings = state.settings
            catalog = state.catalog
            activeModel = state.activeModel
            backendStatus = state.status
            aiCoreStatus = state.aiCore
            crashGuardFailed = state.failed
            lastAiStats = state.stats
            installedModels = state.installed
            partialModels = state.partial
        }
    }

    /** Whether a model file download is queued or running, even if this screen has not heard of it yet. */
    private fun modelDownloadPending(): Boolean = runCatching {
        WorkManager.getInstance(app).getWorkInfosForUniqueWork(ModelDownloadWorker.WORK_NAME).get().any { !it.state.isFinished }
    }.getOrDefault(true)

    internal fun modelUi(spec: ModelSpec): ModelUi = modelUi(
        ModelState(
            spec = spec,
            selected = spec.id == activeModel.id,
            installed = spec.id in installedModels,
            compatibility = DeviceProfiler.assess(deviceFacts, spec, aiCoreAvailable, aiCoreSupported),
            status = when {
                spec.id == activeModel.id -> backendStatus
                spec.runtime == RuntimeKind.MLKIT_GENAI -> aiCoreStatus
                else -> null
            },
            fileDownloadId = downloadingModelId,
            systemDownloading = aiCoreDownloading,
            downloadQueued = modelDownloadQueued,
            network = networkDecision,
            partialBytes = partialModels[spec.id] ?: 0L,
            verifying = modelVerifying,
        ),
    )

    private fun observeModelDownloads() {
        viewModelScope.launch {
            WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(ModelDownloadWorker.WORK_NAME).collect { infos ->
                val info = ModelDownloadWorker.pickCurrentWork(infos, followedWorkId)
                if (info == null) {
                    downloadingModelId = null
                    modelDownloadQueued = false
                    modelVerifying = false
                    modelProgress = null
                    followedWorkId = null
                    lastObservedWorkState = null
                    return@collect
                }
                when (info.state) {
                    WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING -> {
                        val id = info.progress.getString(ModelDownloadWorker.KEY_MODEL_ID) ?: ModelDownloadWorker.modelIdOf(info) ?: downloadingModelId
                        val done = info.progress.getLong(ModelDownloadWorker.KEY_DONE, 0L)
                        val total = info.progress.getLong(ModelDownloadWorker.KEY_TOTAL, 0L)
                        val pct = info.progress.getInt(ModelDownloadWorker.KEY_PERCENT, 0)
                        downloadingModelId = id
                        modelDownloadQueued = info.state == WorkInfo.State.ENQUEUED
                        modelVerifying = info.state == WorkInfo.State.RUNNING && info.progress.getString(ModelDownloadWorker.KEY_PHASE) == ModelDownloadWorker.PHASE_VERIFYING
                        modelDownloadedBytes = done
                        modelTotalBytes = total
                        modelProgress = if (total > 0L) (done.toFloat() / total).coerceIn(0f, 1f) else pct / 100f
                    }
                    WorkInfo.State.SUCCEEDED -> {
                        val wasRunning = info.id == followedWorkId && (lastObservedWorkState == WorkInfo.State.RUNNING || lastObservedWorkState == WorkInfo.State.ENQUEUED)
                        downloadingModelId = null
                        modelDownloadQueued = false
                        modelVerifying = false
                        modelProgress = null
                        if (wasRunning) {
                            onModelDownloaded(info.outputData.getString(ModelDownloadWorker.KEY_MODEL_ID) ?: ModelDownloadWorker.modelIdOf(info))
                            reloadStorage()
                        }
                    }
                    WorkInfo.State.FAILED -> {
                        val wasRunning = info.id == followedWorkId && (lastObservedWorkState == WorkInfo.State.RUNNING || lastObservedWorkState == WorkInfo.State.ENQUEUED)
                        downloadingModelId = null
                        modelDownloadQueued = false
                        modelVerifying = false
                        modelProgress = null
                        if (wasRunning) {
                            val name = ModelDownloadWorker.modelIdOf(info)?.let { id -> catalog.firstOrNull { it.id == id }?.displayName } ?: "the model"
                            postNotice(ModelDownloadWorker.failureText(info.outputData.getString(ModelDownloadWorker.KEY_ERROR), info.outputData.getInt(ModelDownloadWorker.KEY_STATUS, 0), name), isError = true)
                            refreshAiState()
                        }
                    }
                    WorkInfo.State.CANCELLED -> {
                        downloadingModelId = null
                        modelDownloadQueued = false
                        modelVerifying = false
                        modelProgress = null
                    }
                    else -> {}
                }
                lastObservedWorkState = info.state
                followedWorkId = info.id
            }
        }
    }

    fun updateMemorySettings(settings: MemorySaverSettings) {
        memoryPreferences.save(settings)
        memorySettings = settings
        reloadStorage()
    }

    fun setCleanupIncluded(show: Show, included: Boolean) = launchIO {
        store.setCleanupIncluded(show.id, included)
    }

    fun cleanStorage(approved: List<CleanupFile>) {
        if (cleaning) return
        cleaning = true
        launchIO {
            try {
                val result = Sync.cleanStorage(app, approved)
                postInfo("${count(result.removed, "file")} removed · ${formatBytes(result.freedBytes)} freed" +
                    if (result.failed > 0) " · ${count(result.failed, "file")} could not be removed or became protected" else "")
            } finally { cleaning = false }
        }
    }

    private fun count(n: Int, noun: String) = "$n $noun${if (n == 1) "" else "s"}"

    fun showTitle(id: Long) = shows.firstOrNull { it.id == id }?.title ?: ""

    private fun launchIO(block: suspend () -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        try { block() } catch (e: CancellationException) { throw e }
        catch (e: WifiOnlyBlocked) { postInfo(e.message ?: "Downloads are set to Wi-Fi only.") }
        catch (e: Exception) { postError("App", "action_failed", ErrorText.describe(e), e) }
        withContext(Dispatchers.Main) { reload() }
    }

    // ---- episodes -----------------------------------------------------------------------------

    fun refresh() = launchIO {
        busy = "Checking for new episodes…"
        // Cleared even when the check fails, so the screen doesn't stay busy.
        val results = try { Sync.refreshAll(app) } finally { busy = null }
        val failed = results.filter { it.error != null }
        val skipped = results.sumOf { it.skippedWifiOnly }
        val summary = "${results.sumOf { it.newEpisodes }} new, ${results.sumOf { it.downloaded }} downloaded, " +
            "${results.sumOf { it.deleted }} removed" +
            DownloadPolicy.waitingNote(skipped, results.firstNotNullOfOrNull { it.waitingFor }).let { if (it.isEmpty()) "" else " · $it" } +
            if (failed.isEmpty()) "" else " · ${count(failed.size, "show")} failed: ${failed.first().error}"
        postNotice(summary, isError = failed.isNotEmpty())
    }

    fun download(ep: Episode) = launchIO {
        busy = "Downloading ${ep.title}…"
        try { Sync.download(app, ep.id) } finally { busy = null }
    }

    fun toggleKept(ep: Episode) = launchIO { store.setKept(ep.id, !ep.kept) }
    fun markPlayed(ep: Episode, played: Boolean) = launchIO { store.markPlayed(ep.id, played); Sync.applyPolicy(app, ep.showId) }

    /** Manual removals run one at a time and report back to the screen that asked, where a snackbar could be hidden. */
    var removing by mutableStateOf(false); private set
    var removeError by mutableStateOf<String?>(null); private set
    fun clearRemoveError() { removeError = null }

    private fun remove(onDone: () -> Unit, block: suspend () -> Unit) {
        if (removing) return
        removing = true
        removeError = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { block() }
                onDone()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val err = e.message ?: "Could not remove it. Try again."
                AppLogs.record("Remove", "remove_failed", e)
                removeError = err
            }
            finally {
                removing = false
                reload()
            }
        }
    }

    fun removeDownload(ep: Episode, onDone: () -> Unit = {}) = remove(onDone) { Sync.removeDownload(app, ep.id) }

    var loadedShowId by mutableStateOf<Long?>(null); private set

    fun syncLoadedEpisode(episodeId: Long?) {
        if (episodeId == null) {
            loadedShowId = null
            return
        }
        viewModelScope.launch {
            val found = try {
                withContext(Dispatchers.IO) { store.episode(episodeId)?.showId }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { null }
            loadedShowId = found
        }
    }

    // ---- shows --------------------------------------------------------------------------------

    /** The text in the Add field. Kept here so it survives switching tabs. */
    var searchDraft by mutableStateOf("")
    /** What the results on screen are for, whatever the field says now. */
    var searchedQuery by mutableStateOf(""); private set
    var searchError by mutableStateOf<String?>(null); private set

    fun search(input: String) {
        val query = input.trim()
        if (searching || query.isEmpty()) return
        searching = true
        searchedOnce = false
        searchError = null
        searchedQuery = query
        candidates = emptyList()
        viewModelScope.launch {
            try {
                candidates = withContext(Dispatchers.IO) { Discover.find(app, query) }
                searchedOnce = true
            } catch (e: CancellationException) { throw e }
            catch (e: ResponseTooLarge) { searchError = "This link is too large to load (more than ${e.limitBytes / (1024 * 1024)} MB), so it can't be added." }
            catch (e: Exception) {
                AppLogs.record("Search", "search_failed", e, ErrorText.statusOf(e))
                searchError = "The search could not be finished. Check your connection or the link, then try again."
            }
            finally { searching = false }
        }
    }

    fun subscribe(c: Candidate, keepLatest: Int = 3) = launchIO {
        busy = "Subscribing to ${c.title}…"
        try {
            val feed = Net.fetchFeed(c.feedUrl)
            val id = store.subscribe(c.feedUrl, feed.copy(artUrl = feed.artUrl ?: c.artUrl), keepLatest)
            withContext(Dispatchers.Main) { reload() }
            val result = Sync.refreshOne(app, id) { done, total ->
                busy = if (done < total) "Downloading ${feed.title}: ${done + 1} of $total..." else "Finishing ${feed.title}..."
            }
            val skipped = result?.skippedWifiOnly ?: 0
            val wifiNote = DownloadPolicy.waitingNote(skipped, result?.waitingFor).let { if (it.isEmpty()) "" else " $it" }
            if (result?.error != null) {
                postNotice("Subscribed to ${feed.title}. Some downloads could not finish: ${result.error}. Use Check now to retry.$wifiNote", isError = true)
            } else {
                postInfo("Subscribed to ${feed.title}. ${count(result?.downloaded ?: 0, "episode")} downloaded.$wifiNote")
            }
        } finally { busy = null }
    }

    fun unsubscribe(show: Show, onDone: () -> Unit = {}) =
        remove({ forgetShow(show.id); onDone() }) { Sync.unsubscribe(app, show.id) }

    /**
     * After a show is deleted nothing on screen, and nothing still running, may point at its
     * episodes. Runs only when the deletion succeeded, so a failed one leaves sources usable.
     */
    private fun forgetShow(showId: Long) {
        when {
            // The sources of an answer in progress aren't known yet, so it is stopped either way.
            aiBusy -> {
                stopAsk()
                askError = "A show was removed while this answer was being written. Ask again."
            }
            answerCitesShow(answer, showId) -> {
                stopAsk()
                askError = "This answer quoted a show you unsubscribed from, so it was removed. Ask again."
            }
        }
        if (summarizingEpisode?.showId == showId) summaryJob?.cancel()
        if (openEpisode?.showId == showId) openEpisode = null
    }

    /** Ends the current answer. Anything the old request still emits is ignored. */
    private fun stopAsk() {
        askToken++
        askJob?.cancel()
        aiBusy = false
        answer = null
    }

    /**
     * Plays the episode as it is stored now, read off the main thread, so a source or row on screen
     * that belongs to a deleted show can't stream its cached address or reach another show.
     */
    fun playLive(ep: Episode, play: (Episode) -> Unit) {
        viewModelScope.launch {
            val live = try { withContext(Dispatchers.IO) { store.episode(ep.id) } }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { null }
            if (sameEpisode(ep, live)) play(live!!)
            else postInfo("This episode is no longer in your library.")
        }
    }

    fun setEpisodeSelection(show: Show, keepLatest: Int) = launchIO {
        busy = "Updating episodes for ${show.title}..."
        try {
            val result = Sync.setEpisodeSelection(app, show.id, keepLatest,
                onSaved = { withContext(Dispatchers.Main) { reload() } },
                onProgress = { done, total ->
                    busy = if (done < total) "Downloading ${show.title}: ${done + 1} of $total..." else "Finishing ${show.title}..."
                },
            )
            val skipped = result?.skippedWifiOnly ?: 0
            val wifiNote = DownloadPolicy.waitingNote(skipped, result?.waitingFor).let { if (it.isEmpty()) "" else " $it" }
            if (result?.error != null) {
                postNotice("Episode choice saved. Some downloads could not finish: ${result.error}. Use Check now to retry.$wifiNote", isError = true)
            } else {
                postInfo("${episodeSelectionLabel(keepLatest)} selected. ${count(result?.downloaded ?: 0, "episode")} downloaded.$wifiNote")
            }
        } finally { busy = null }
    }

    fun loadEpisodesForPicker(showId: Long, onLoaded: (List<Episode>) -> Unit) {
        viewModelScope.launch {
            val eps = try {
                withContext(Dispatchers.IO) { store.episodes(showId) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                AppLogs.record("Picker", "picker_load_failed", e)
                emptyList()
            }
            onLoaded(eps)
        }
    }

    fun downloadSpecificEpisodes(show: Show, episodeIds: Set<Long>) = launchIO {
        if (episodeIds.isEmpty()) return@launchIO
        busy = "Downloading episodes for ${show.title}…"
        try {
            val result = Sync.downloadEpisodes(app, show.id, episodeIds) { done, total ->
                busy = if (done < total) "Downloading ${show.title}: ${done + 1} of $total..." else "Finishing ${show.title}..."
            }
            val skipped = result?.skippedWifiOnly ?: 0
            val wifiNote = DownloadPolicy.waitingNote(skipped, result?.waitingFor).let { if (it.isEmpty()) "" else " $it" }
            if (result?.error != null) {
                postNotice("Some picked downloads could not finish: ${result.error}.$wifiNote", isError = true)
            } else {
                postInfo("${count(result?.downloaded ?: 0, "picked episode")} downloaded and protected.$wifiNote")
            }
        } finally { busy = null }
    }

    // ---- on-device AI -------------------------------------------------------------------------

    fun downloadModel(spec: ModelSpec = activeModel, confirmedDataPlan: Boolean = false) {
        if (spec.runtime == RuntimeKind.MLKIT_GENAI) {
            downloadAiCoreModel()
            return
        }
        if (spec.downloadUrl == null) {
            postInfo("Import ${spec.fileName ?: "a model file"} from storage to use ${spec.displayName}.")
            return
        }
        val dest = ModelCatalog.fileFor(app, spec)
        val partBytes = dest?.let { File(it.path + ".part").length() } ?: 0L
        val freeBytes = runCatching { StatFs(app.filesDir.path).availableBytes }.getOrDefault(Long.MAX_VALUE)
        if (!ModelDownloadWorker.hasRoom(spec.sizeBytes, partBytes, freeBytes)) {
            postNotice(ModelDownloadWorker.failureText(ModelDownloadWorker.ERR_NO_SPACE, 0, spec.displayName), isError = true)
            return
        }
        if (!confirmedDataPlan && DownloadPolicy.usesDataPlan(DownloadPolicy.currentFacts(app), wifiOnlyDownloads)) { meteredDownloadPrompt = spec; return }
        downloadingModelId = spec.id
        modelProgress = 0f
        viewModelScope.launch(Dispatchers.IO) { ModelDownloadWorker.enqueue(app, spec.id) }
        when (DownloadPolicy.decision(app)) {
            NetworkDecision.WAIT_FOR_WIFI -> postInfo("Queued ${spec.displayName}. Waiting for Wi-Fi (change in Storage).")
            NetworkDecision.WAIT_FOR_CONNECTION -> postInfo("Queued ${spec.displayName}. It will start once you're online.")
            NetworkDecision.ALLOWED -> Unit
        }
    }

    fun cancelModelDownload() {
        ModelDownloadWorker.cancel(app)
        downloadingModelId = null
        modelDownloadQueued = false
        modelVerifying = false
        modelProgress = null
        postInfo("Model download paused. Partial progress is kept for resume.")
        refreshAiState()
    }

    /** A model file finished downloading and passed its checksum. It replaces the current model only if that one does not work. */
    private fun onModelDownloaded(modelId: String?) {
        viewModelScope.launch {
            val spec = modelId?.let { id -> catalog.firstOrNull { it.id == id } }
            val verified = spec != null && withContext(Dispatchers.IO) {
                ModelCatalog.fileFor(app, spec)?.let { ModelCatalog.isVerified(it, spec) } ?: false
            }
            val activeReady = backendStatus is BackendStatus.Ready && activeModel.id != spec?.id
            if (spec != null && spec.id != activeModel.id && switchAfterDownload(activeReady, verified)) {
                withContext(Dispatchers.IO) { AiRuntime.switchModel(app, spec.id) }
                postInfo("${spec.displayName} is downloaded and checked. Ask and Summarize use it now.")
            } else if (spec != null && spec.id != activeModel.id) {
                postInfo("${spec.displayName} is downloaded and checked. Tap Use to switch to it.")
            } else {
                postInfo("${spec?.displayName ?: "The model"} is downloaded and ready on this phone.")
            }
            refreshAiState()
        }
    }

    fun confirmMeteredDownload() { val spec = meteredDownloadPrompt ?: return; meteredDownloadPrompt = null; downloadModel(spec, confirmedDataPlan = true) }
    fun dismissMeteredDownload() { meteredDownloadPrompt = null }
    fun openDownloadSettings() { downloadSettingsRequest++ }

    private fun downloadAiCoreModel() {
        if (aiCoreDownloading) return
        aiCoreDownloading = true
        viewModelScope.launch {
            try {
                val ok = withContext(Dispatchers.IO) { AiRuntime.downloadAiCoreModel(app) }
                postInfo(if (ok) "Gemini Nano (System AI) is ready." else "System AI download did not complete.")
            } catch (e: Exception) {
                postError("AiCore", "system_ai_download_failed", "System AI download failed: ${e.message}", e)
            } finally {
                aiCoreDownloading = false
                refreshAiState()
            }
        }
    }

    fun selectModel(modelId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { AiRuntime.switchModel(app, modelId) }
            refreshAiState()
        }
    }

    fun updateAiSettings(updated: AiSettings) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AiRuntime.saveSettings(app, updated)
                AiRuntime.unload()
            }
            refreshAiState()
        }
    }

    fun deleteModel(spec: ModelSpec) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { AiRuntime.deleteModelFile(app, spec) }
            postInfo(if (ok) "Removed ${spec.displayName}" else "Could not remove ${spec.displayName}")
            refreshAiState()
            reloadStorage()
        }
    }

    fun importModel(uri: Uri) {
        if (importingModel) return
        importingModel = true
        busy = "Importing local model file…"
        viewModelScope.launch {
            try {
                val spec = AiRuntime.importModelUri(app, uri)
                AiRuntime.switchModel(app, spec.id)
                postInfo("Imported ${spec.displayName}")
            } catch (e: Exception) {
                postError("ImportModel", "model_import_failed", "Could not import model: ${e.message}", e)
            } finally {
                busy = null
                importingModel = false
                refreshAiState()
                reloadStorage()
            }
        }
    }

    fun resetCrashGuard() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AiRuntime.crashGuard(app).reset()
                AiRuntime.unload()
            }
            postInfo("Accelerator crash guard reset.")
            refreshAiState()
        }
    }

    fun unloadAiModel() {
        viewModelScope.launch {
            AiRuntime.unload()
            postInfo("On-device AI engine unloaded from RAM.")
            refreshAiState()
        }
    }

    /** Contacts the server only when asked to. */
    fun probeLocalServer(baseUrl: String, apiKey: String, keyOrigin: String) {
        clearLocalServer()
        checkingLocalServer = true
        serverJob = viewModelScope.launch {
            try {
                val found = LocalHttpBackend.fetchModels(baseUrl, apiKey, keyOrigin)
                localServerModels = found
                if (found.isEmpty()) localServerError = "Connected, but no chat models were reported."
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                AppLogs.record("LocalServer", "server_probe_failed", e)
                localServerError = "Not connected: ${e.message ?: "the server did not answer"}"
            }
            checkingLocalServer = false
        }
    }

    /** Drops results that belong to an address that has since changed. */
    fun clearLocalServer() {
        serverJob?.cancel()
        checkingLocalServer = false
        localServerModels = emptyList()
        localServerError = null
    }

    private var summaryJob: Job? = null
    private var summarizingEpisode: Episode? = null

    fun summarize(ep: Episode) {
        if (summarizing != null) return
        summarizing = ep.id
        summarizingEpisode = ep
        streamingSummary = ""
        summaryError = null
        summaryJob = viewModelScope.launch {
            try {
                Summarizer.summarizeStream(app, store, ep).collect { partial ->
                    streamingSummary = partial
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val text = (e as? ModelOpenFailed)?.message ?: "Could not summarize: ${e.message}"
                AppLogs.record("Summarize", "summarize_failed", e)
                if (e is ModelOpenFailed) refreshAiState()
                summaryError = ep.id to text
                // The episode page shows it inline; elsewhere it still needs saying.
                if (openEpisode?.id != ep.id) { postNotice(text, isError = true) }
            }
            finally {
                summarizing = null
                summarizingEpisode = null
                streamingSummary = null
                lastAiStats = AiRuntime.lastStats
                reload()
            }
        }
    }

    fun clearSummary(ep: Episode) {
        if (summarizing == ep.id) return
        if (summaryError?.first == ep.id) summaryError = null
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.setSummary(ep.id, null) }
            reload()
        }
    }

    /** The saved summary stays until the new one is complete; only Clear summary deletes it. */
    fun regenerateSummary(ep: Episode) = summarize(ep)

    /** The question the answer on screen belongs to, separate from the text being typed. */
    var askedQuestion by mutableStateOf<String?>(null); private set
    var askError by mutableStateOf<String?>(null); private set
    /** Counts submissions, so asking the same question twice still counts as a new request. */
    var askRequest by mutableStateOf(0); private set
    /** The model that was asked, which may no longer be the selected one. */
    var answerModel by mutableStateOf(""); private set

    private var askJob: Job? = null
    /** Identifies the current request; a stopped one can't write its late output. */
    private var askToken = 0L

    fun ask(question: String) {
        if (aiBusy || question.isBlank()) return
        val q = question.trim()
        val token = ++askToken
        aiBusy = true
        answer = null
        askError = null
        askedQuestion = q
        answerModel = activeModel.displayName
        askRequest++
        askJob = viewModelScope.launch {
            try {
                Ask.askStream(app, store, q).collect { partial ->
                    if (token == askToken) answer = partial
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                AppLogs.record("Ask", "ask_failed", e)
                if (token == askToken) askError = (e as? ModelOpenFailed)?.message
                    ?: "The answer could not be finished. Check the AI model or server and try again."
                // The model card should now say why the model cannot be used.
                if (e is ModelOpenFailed) refreshAiState()
            } finally {
                if (token == askToken) aiBusy = false
                lastAiStats = AiRuntime.lastStats
            }
        }
    }

    // ---- debug worker triggers (Phase 0 fast feedback) ----------------------------------------

    fun debugRunRefreshWorker() {
        WorkManager.getInstance(app).enqueue(OneTimeWorkRequestBuilder<RefreshWorker>().build())
        postInfo("Enqueued one-time RefreshWorker.")
    }

    fun debugRunCleanupWorker() {
        WorkManager.getInstance(app).enqueue(OneTimeWorkRequestBuilder<CleanupWorker>().build())
        postInfo("Enqueued one-time CleanupWorker.")
    }

    private data class AiSnapshot(
        val facts: DeviceFacts,
        val settings: AiSettings,
        val catalog: List<ModelSpec>,
        val activeModel: ModelSpec,
        val status: BackendStatus,
        val aiCore: BackendStatus,
        val failed: Set<String>,
        val stats: InferenceStats?,
        val installed: Set<String>,
        val partial: Map<String, Long>,
    )
}

/** Whether [answer] quotes any episode of [showId]. */
internal fun answerCitesShow(answer: Answer?, showId: Long): Boolean =
    answer?.sources?.any { it.episode.showId == showId } == true
