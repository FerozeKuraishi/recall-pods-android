package app.recall.pods.policy

data class PickerCandidate(
    val id: Long,
    val title: String,
    val pubTs: Long,
    val downloaded: Boolean,
    val played: Boolean,
    val kept: Boolean,
    val autoDownloadBlocked: Boolean = false,
)

object EpisodePicker {
    fun selectableIds(episodes: List<PickerCandidate>): List<Long> =
        episodes.filter { !it.downloaded }
            .sortedWith(compareByDescending<PickerCandidate> { it.pubTs }.thenByDescending { it.id })
            .map { it.id }

    fun selectNextMore(episodes: List<PickerCandidate>, alreadySelected: Set<Long>, count: Int): Set<Long> {
        if (count <= 0) return alreadySelected
        val extras = selectableIds(episodes)
            .filter { it !in alreadySelected }
            .take(count)
        return alreadySelected + extras
    }

    fun planManualDownload(episodes: List<PickerCandidate>, requestedIds: Set<Long>): List<Long> =
        selectableIds(episodes).filter { it in requestedIds }

    fun filterCandidates(items: List<PickerCandidate>, query: String): List<PickerCandidate> {
        val q = query.trim()
        if (q.isEmpty()) return items
        return items.filter { it.title.contains(q, ignoreCase = true) }
    }
}
