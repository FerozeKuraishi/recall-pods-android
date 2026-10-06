package app.recall.pods.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.recall.pods.ai.Answer
import app.recall.pods.ai.Ask
import app.recall.pods.ai.Discover
import app.recall.pods.ai.LocalLlm
import app.recall.pods.ai.Summarizer
import app.recall.pods.data.Store
import app.recall.pods.data.Sync
import app.recall.pods.feed.Net
import app.recall.pods.model.Candidate
import app.recall.pods.model.Episode
import app.recall.pods.model.Show
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(private val app: Application) : AndroidViewModel(app) {
    val store = Store.get(app)

    var shows by mutableStateOf<List<Show>>(emptyList()); private set
    var inbox by mutableStateOf<List<Episode>>(emptyList()); private set
    var busy by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<String?>(null)

    var candidates by mutableStateOf<List<Candidate>>(emptyList()); private set
    var searching by mutableStateOf(false); private set
    var searchedOnce by mutableStateOf(false); private set

    var modelReady by mutableStateOf(LocalLlm.isReady(app)); private set
    var modelProgress by mutableStateOf<Float?>(null); private set
    var aiBusy by mutableStateOf(false); private set
    var answer by mutableStateOf<Answer?>(null); private set
    var summarizing by mutableStateOf<Long?>(null); private set

    init { reload() }

    fun reload() {
        shows = store.shows()
        inbox = store.inbox()
    }

    fun showTitle(id: Long) = shows.firstOrNull { it.id == id }?.title ?: ""

    private fun launchIO(block: suspend () -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        try { block() } catch (e: Exception) { message = e.message ?: e.javaClass.simpleName }
        withContext(Dispatchers.Main) { reload() }
    }

    // ---- episodes -----------------------------------------------------------------------------

    fun refresh() = launchIO {
        busy = "Checking for new episodes…"
        val results = Sync.refreshAll(app)
        busy = null
        val failed = results.filter { it.error != null }
        message = "${results.sumOf { it.newEpisodes }} new, ${results.sumOf { it.downloaded }} downloaded, " +
            "${results.sumOf { it.deleted }} removed" + if (failed.isEmpty()) "" else " · ${failed.size} show(s) failed: ${failed.first().error}"
    }

    fun download(ep: Episode) = launchIO {
        busy = "Downloading ${ep.title}…"
        try { Sync.downloadEpisode(app, store, ep); Sync.indexText(store, store.episode(ep.id)!!) } finally { busy = null }
    }

    fun toggleKept(ep: Episode) = launchIO { store.setKept(ep.id, !ep.kept) }
    fun markPlayed(ep: Episode, played: Boolean) = launchIO { store.markPlayed(ep.id, played); Sync.applyPolicy(app, ep.showId) }
    fun removeDownload(ep: Episode) = launchIO { store.deleteFile(ep) }

    // ---- shows --------------------------------------------------------------------------------

    fun search(input: String) {
        searching = true; candidates = emptyList()
        viewModelScope.launch(Dispatchers.IO) {
            val found = runCatching { Discover.find(app, input) }.getOrElse { message = it.message; emptyList() }
            withContext(Dispatchers.Main) { candidates = found; searching = false; searchedOnce = true }
        }
    }

    fun subscribe(c: Candidate) = launchIO {
        busy = "Subscribing to ${c.title}…"
        try {
            val feed = Net.fetchFeed(c.feedUrl)
            val id = store.subscribe(c.feedUrl, feed.copy(artUrl = feed.artUrl ?: c.artUrl))
            Sync.refreshOne(app, id)   // downloads the latest N
            message = "Subscribed to ${feed.title}"
        } finally { busy = null }
    }

    fun unsubscribe(show: Show) = launchIO { store.unsubscribe(show.id) }

    fun setPolicy(show: Show, keepLatest: Int, autoDelete: Boolean) = launchIO {
        store.setPolicy(show.id, keepLatest, autoDelete)
        Sync.refreshOne(app, show.id)
    }

    // ---- on-device AI -------------------------------------------------------------------------

    fun downloadModel() {
        modelProgress = 0f
        viewModelScope.launch {
            try {
                LocalLlm.downloadModel(app) { done, total -> if (total > 0) modelProgress = done.toFloat() / total }
                modelReady = LocalLlm.isReady(app)
            } catch (e: Exception) { message = "Model download failed: ${e.message}" }
            modelProgress = null
        }
    }

    fun summarize(ep: Episode) {
        if (summarizing != null) return
        summarizing = ep.id
        viewModelScope.launch {
            try { withContext(Dispatchers.Default) { Summarizer.summarize(app, store, ep) } }
            catch (e: Exception) { message = "Could not summarize: ${e.message}" }
            summarizing = null
            reload()
        }
    }

    fun ask(question: String) {
        if (aiBusy || question.isBlank()) return
        aiBusy = true; answer = null
        viewModelScope.launch {
            try { answer = withContext(Dispatchers.Default) { Ask.ask(app, store, question) } }
            catch (e: Exception) { message = "Could not answer: ${e.message}" }
            aiBusy = false
        }
    }
}
