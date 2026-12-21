package app.recall.pods.model

enum class TextSource {
    NONE,
    SHOW_NOTES,
    FEED_TRANSCRIPT,
    LOCAL_STT;

    companion object {
        fun fromDb(raw: String?): TextSource =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class TranscriptionStatus {
    NONE,
    QUEUED,
    RUNNING,
    DONE,
    FAILED;

    companion object {
        fun fromDb(raw: String?): TranscriptionStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

data class Show(
    val id: Long,
    val title: String,
    val author: String,
    val feedUrl: String,
    val artUrl: String?,
    /** Newest N episodes to download, or Retention.ALL_EPISODES (-1) for the full archive. */
    val keepLatest: Int,
    /** When false nothing is ever deleted automatically for this show. */
    val autoDelete: Boolean,
)

data class Episode(
    val id: Long,
    val showId: Long,
    val guid: String,
    val title: String,
    val pubTs: Long,
    val audioUrl: String,
    val durationS: Int,
    val description: String,
    val artUrl: String?,
    val filePath: String?,
    val played: Boolean,
    val playedAt: Long?,
    /** Pinned by the user: never auto-deleted. */
    val kept: Boolean,
    val positionMs: Long,
    val transcriptUrl: String?,
    val hasTranscript: Boolean,
    val summary: String?,
    val downloadedAt: Long? = null,
    val autoDownloadBlocked: Boolean = false,
    val textSource: TextSource = TextSource.NONE,
    val transcriptionStatus: TranscriptionStatus = TranscriptionStatus.NONE,
) {
    val downloaded: Boolean get() = filePath != null
}

data class ParsedEpisode(
    val guid: String,
    val title: String,
    val pubTs: Long,
    val audioUrl: String,
    val durationS: Int,
    val description: String,
    val artUrl: String?,
    val transcriptUrl: String?,
)

data class ParsedFeed(
    val title: String,
    val author: String,
    val artUrl: String?,
    val episodes: List<ParsedEpisode>,
)

/** One timed piece of a transcript. */
data class Segment(val startS: Double, val endS: Double, val text: String)

data class Chunk(val episodeId: Long, val startS: Double, val text: String)

/** A directory search hit that can be subscribed to. */
data class Candidate(val title: String, val author: String, val feedUrl: String, val artUrl: String?)
