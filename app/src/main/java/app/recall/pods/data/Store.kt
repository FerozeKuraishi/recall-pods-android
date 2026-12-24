package app.recall.pods.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.recall.pods.model.Chunk
import app.recall.pods.model.Episode
import app.recall.pods.model.ParsedFeed
import app.recall.pods.model.Show
import app.recall.pods.model.TextSource
import app.recall.pods.model.TranscriptionStatus
import app.recall.pods.policy.EpState
import app.recall.pods.policy.PlaybackFiles
import app.recall.pods.policy.Retention
import java.io.File

/** The next id: above every id handed out before ([lastIssued]) and every row still present ([maxPresent]). */
internal fun nextId(lastIssued: Long, maxPresent: Long): Long = maxOf(lastIssued, maxPresent, 0L) + 1

/** [live] is the row [saved] was read from: still there, in the same show, for the same feed item. */
internal fun sameEpisode(saved: Episode, live: Episode?): Boolean =
    live != null && live.id == saved.id && live.showId == saved.showId && live.guid == saved.guid

/** What a partly failed unsubscribe did: the show stays, and some downloads may already be gone. */
internal fun unsubscribeFailure(failed: Int, downloaded: Int): String {
    val removed = (downloaded - failed).coerceAtLeast(0)
    val noun = if (downloaded == 1) "download" else "downloads"
    return "$failed of $downloaded $noun could not be removed, so you are still subscribed." +
        (if (removed > 0) " The other $removed ${if (removed == 1) "was" else "were"} removed from this phone." else "") +
        " Try again."
}

/** All persistent state: subscriptions, episodes and the text chunks used for search. */
class Store private constructor(private val context: Context) :
    SQLiteOpenHelper(context, "recall-pods.db", null, 4) {

    override fun onCreate(db: SQLiteDatabase) {
        createIdCounters(db)
        db.execSQL(
            """CREATE TABLE shows(
                id INTEGER PRIMARY KEY, title TEXT NOT NULL, author TEXT NOT NULL DEFAULT '',
                feed_url TEXT NOT NULL UNIQUE, art_url TEXT,
                keep_latest INTEGER NOT NULL DEFAULT 3, auto_delete INTEGER NOT NULL DEFAULT 1,
                added_at INTEGER NOT NULL)""",
        )
        db.execSQL(
            """CREATE TABLE episodes(
                id INTEGER PRIMARY KEY, show_id INTEGER NOT NULL REFERENCES shows(id) ON DELETE CASCADE,
                guid TEXT NOT NULL, title TEXT NOT NULL, pub_ts INTEGER NOT NULL, audio_url TEXT NOT NULL,
                duration_s INTEGER NOT NULL DEFAULT 0, description TEXT NOT NULL DEFAULT '', art_url TEXT,
                file_path TEXT, played INTEGER NOT NULL DEFAULT 0, played_at INTEGER,
                kept INTEGER NOT NULL DEFAULT 0, position_ms INTEGER NOT NULL DEFAULT 0,
                transcript_url TEXT, has_transcript INTEGER NOT NULL DEFAULT 0, summary TEXT,
                downloaded_at INTEGER, auto_download_blocked INTEGER NOT NULL DEFAULT 0,
                text_source TEXT NOT NULL DEFAULT 'NONE',
                transcription_status TEXT NOT NULL DEFAULT 'NONE',
                UNIQUE(show_id, guid))""",
        )
        db.execSQL("CREATE INDEX idx_ep_show_pub ON episodes(show_id, pub_ts DESC)")
        db.execSQL(
            """CREATE TABLE chunks(
                id INTEGER PRIMARY KEY, episode_id INTEGER NOT NULL REFERENCES episodes(id) ON DELETE CASCADE,
                start_s REAL NOT NULL, text TEXT NOT NULL)""",
        )
        db.execSQL("CREATE INDEX idx_chunks_ep ON chunks(episode_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE episodes ADD COLUMN downloaded_at INTEGER")
            db.execSQL("ALTER TABLE episodes ADD COLUMN auto_download_blocked INTEGER NOT NULL DEFAULT 0")
            // Existing downloads receive a full grace period after the upgrade.
            db.execSQL("UPDATE episodes SET downloaded_at=? WHERE file_path IS NOT NULL", arrayOf(System.currentTimeMillis()))
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE episodes ADD COLUMN text_source TEXT NOT NULL DEFAULT 'NONE'")
            db.execSQL("ALTER TABLE episodes ADD COLUMN transcription_status TEXT NOT NULL DEFAULT 'NONE'")
            db.execSQL(
                """UPDATE episodes SET text_source = CASE
                    WHEN has_transcript = 1 AND transcript_url IS NOT NULL THEN 'FEED_TRANSCRIPT'
                    WHEN has_transcript = 1 THEN 'SHOW_NOTES'
                    ELSE 'NONE' END""",
            )
        }
        if (oldVersion < 4) {
            createIdCounters(db)
            // Ids deleted before this version can't be known, except from audio files left behind.
            val fileMax = File(context.filesDir, "episodes").list().orEmpty()
                .maxOfOrNull { it.substringBefore('.').toLongOrNull() ?: 0L } ?: 0L
            db.execSQL("INSERT OR REPLACE INTO id_counters(name, last_id) SELECT 'shows', IFNULL(MAX(id), 0) FROM shows")
            db.execSQL(
                "INSERT OR REPLACE INTO id_counters(name, last_id) SELECT 'episodes', MAX(IFNULL(MAX(id), 0), ?) FROM episodes",
                arrayOf(fileMax),
            )
        }
    }

    /**
     * SQLite gives a new row the highest id plus one, so deleting a show frees its ids for the next
     * subscription. The player, saved positions, summaries and audio file names all refer to an
     * episode by id, so a reused id would hand one show's state to another. These counters make
     * every show and episode id new.
     */
    private fun createIdCounters(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS id_counters(name TEXT PRIMARY KEY, last_id INTEGER NOT NULL)")
    }

    /** Inserts with an id never used before in [table]. Returns the id, or -1 if a unique key already exists. */
    private fun insertWithNewId(db: SQLiteDatabase, table: String, cv: ContentValues): Long {
        val counter = db.rawQuery("SELECT last_id FROM id_counters WHERE name=?", arrayOf(table))
            .use { if (it.moveToFirst()) it.getLong(0) else 0L }
        val maxId = db.rawQuery("SELECT IFNULL(MAX(id), 0) FROM $table", null).use { it.moveToFirst(); it.getLong(0) }
        val id = nextId(counter, maxId)
        cv.put("id", id)
        if (db.insertWithOnConflict(table, null, cv, SQLiteDatabase.CONFLICT_IGNORE) <= 0) return -1
        db.execSQL("INSERT OR REPLACE INTO id_counters(name, last_id) VALUES(?, ?)", arrayOf<Any>(table, id))
        return id
    }

    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }

    // ---- shows ----------------------------------------------------------------------------

    private fun showOf(c: Cursor) = Show(
        id = c.getLong(0), title = c.getString(1), author = c.getString(2), feedUrl = c.getString(3),
        artUrl = c.getString(4), keepLatest = c.getInt(5), autoDelete = c.getInt(6) == 1,
    )

    private val showCols = "id,title,author,feed_url,art_url,keep_latest,auto_delete"

    fun shows(): List<Show> = readableDatabase.rawQuery("SELECT $showCols FROM shows ORDER BY title COLLATE NOCASE", null)
        .use { c -> buildList { while (c.moveToNext()) add(showOf(c)) } }

    fun show(id: Long): Show? = readableDatabase.rawQuery("SELECT $showCols FROM shows WHERE id=?", arrayOf("$id"))
        .use { if (it.moveToFirst()) showOf(it) else null }

    fun isSubscribed(feedUrl: String): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM shows WHERE feed_url=?", arrayOf(feedUrl)).use { it.moveToFirst() }

    @Synchronized
    fun subscribe(feedUrl: String, feed: ParsedFeed, keepLatest: Int = 3): Long {
        require(keepLatest >= 0 || keepLatest == Retention.ALL_EPISODES) { "Invalid episode count" }
        val cv = ContentValues().apply {
            put("title", feed.title); put("author", feed.author); put("feed_url", feedUrl)
            put("art_url", feed.artUrl); put("keep_latest", keepLatest); put("added_at", System.currentTimeMillis())
        }
        val db = writableDatabase
        val showId: Long
        db.beginTransaction()
        try {
            val id = insertWithNewId(db, "shows", cv)
            showId = if (id > 0) id else shows().first { it.feedUrl == feedUrl }.id
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        upsertEpisodes(showId, feed)
        return showId
    }

    @Synchronized
    fun setCleanupIncluded(showId: Long, included: Boolean) {
        writableDatabase.update(
            "shows",
            ContentValues().apply { put("auto_delete", if (included) 1 else 0) },
            "id=?", arrayOf("$showId"),
        )
    }

    @Synchronized
    fun setEpisodeSelection(showId: Long, keepLatest: Int) {
        require(keepLatest > 0 || keepLatest == Retention.ALL_EPISODES) { "Choose a positive episode count or all episodes" }
        writableDatabase.update("shows", ContentValues().apply { put("keep_latest", keepLatest) }, "id=?", arrayOf("$showId"))
    }

    /**
     * Unsubscribing deletes the show, its episodes' rows and their audio files. The show stays if any
     * file can't be removed, and the message says how many were removed anyway.
     */
    fun unsubscribe(showId: Long) {
        val eps = episodes(showId)
        // Checked before anything is deleted: a loaded episode would stop the removal halfway.
        check(eps.none { it.id == PlaybackFiles.episodeId }) {
            "An episode of this show is loaded in the player. Stop playback and try again."
        }
        val downloaded = eps.count { it.filePath != null }
        val failed = eps.count { !deleteFile(it) }
        check(failed == 0) { unsubscribeFailure(failed, downloaded) }
        writableDatabase.delete("shows", "id=?", arrayOf("$showId"))
    }

    // ---- episodes ---------------------------------------------------------------------------

    private val epCols = "id,show_id,guid,title,pub_ts,audio_url,duration_s,description,art_url,file_path," +
        "played,played_at,kept,position_ms,transcript_url,has_transcript,summary,downloaded_at,auto_download_blocked," +
        "text_source,transcription_status"

    private fun epOf(c: Cursor) = Episode(
        id = c.getLong(0), showId = c.getLong(1), guid = c.getString(2), title = c.getString(3), pubTs = c.getLong(4),
        audioUrl = c.getString(5), durationS = c.getInt(6), description = c.getString(7), artUrl = c.getString(8),
        filePath = c.getString(9), played = c.getInt(10) == 1, playedAt = if (c.isNull(11)) null else c.getLong(11),
        kept = c.getInt(12) == 1, positionMs = c.getLong(13), transcriptUrl = c.getString(14),
        hasTranscript = c.getInt(15) == 1, summary = c.getString(16),
        downloadedAt = if (c.isNull(17)) null else c.getLong(17), autoDownloadBlocked = c.getInt(18) == 1,
        textSource = TextSource.fromDb(c.getString(19)),
        transcriptionStatus = TranscriptionStatus.fromDb(c.getString(20)),
    )

    private fun query(where: String, args: Array<String>, order: String, limit: Int? = null): List<Episode> =
        readableDatabase.rawQuery(
            "SELECT $epCols FROM episodes WHERE $where ORDER BY $order" + (limit?.let { " LIMIT $it" } ?: ""), args,
        ).use { c -> buildList { while (c.moveToNext()) add(epOf(c)) } }

    fun episodes(showId: Long): List<Episode> = query("show_id=?", arrayOf("$showId"), "pub_ts DESC")
    fun episode(id: Long): Episode? = query("id=?", arrayOf("$id"), "id").firstOrNull()

    /** The home screen: what is on the phone (or about to be), newest first. */
    fun inbox(): List<Episode> = query("file_path IS NOT NULL OR (played=0 AND auto_download_blocked=0 AND id IN (${latestIdsSql()}))", emptyArray(), "pub_ts DESC")

    private fun latestIdsSql() = """SELECT e.id FROM episodes e JOIN shows s ON s.id=e.show_id WHERE
        s.keep_latest = ${Retention.ALL_EPISODES} OR
        (SELECT COUNT(*) FROM episodes n WHERE n.show_id=e.show_id AND
            (n.pub_ts>e.pub_ts OR (n.pub_ts=e.pub_ts AND n.id>e.id))) < s.keep_latest"""

    @Synchronized
    fun upsertEpisodes(showId: Long, feed: ParsedFeed): Int {
        val db = writableDatabase
        var added = 0
        db.beginTransaction()
        try {
            for (e in feed.episodes) {
                val cv = ContentValues().apply {
                    put("show_id", showId); put("guid", e.guid); put("title", e.title); put("pub_ts", e.pubTs)
                    put("audio_url", e.audioUrl); put("duration_s", e.durationS); put("description", e.description)
                    put("art_url", e.artUrl); put("transcript_url", e.transcriptUrl)
                }
                if (insertWithNewId(db, "episodes", cv) > 0) added++
                // A known episode keeps its id, download and listening state, but follows the feed when
                // the host moves the audio or the transcript (old addresses often stop working). Text taken
                // from show notes is indexed again when a new transcript link appears; a transcript is kept.
                else db.execSQL(
                    """UPDATE episodes SET audio_url=?, transcript_url=?,
                        has_transcript=CASE WHEN ? IS NOT NULL AND transcript_url IS NOT ? AND text_source IN ('NONE','SHOW_NOTES')
                            THEN 0 ELSE has_transcript END
                        WHERE show_id=? AND guid=? AND (audio_url IS NOT ? OR transcript_url IS NOT ?)""",
                    arrayOf<Any?>(e.audioUrl, e.transcriptUrl, e.transcriptUrl, e.transcriptUrl, showId, e.guid, e.audioUrl, e.transcriptUrl),
                )
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return added
    }

    fun states(showId: Long): List<EpState> = episodes(showId).map {
        EpState(it.id, it.pubTs, it.downloaded, it.played, it.playedAt, it.kept, it.downloadedAt, it.autoDownloadBlocked)
    }

    fun setFile(id: Long, path: String) = update(id) {
        put("file_path", path); put("downloaded_at", System.currentTimeMillis()); put("auto_download_blocked", 0)
    }
    @Synchronized fun setKept(id: Long, kept: Boolean) = update(id) { put("kept", if (kept) 1 else 0) }
    fun setPosition(id: Long, ms: Long) = update(id) { put("position_ms", ms) }
    fun setSummary(id: Long, summary: String?) = update(id) {
        if (summary != null) put("summary", summary) else putNull("summary")
    }
    /**
     * Saves a finished summary only while [ep] is still the same episode of the same show, so a
     * summary that finishes after an unsubscribe can't land on a row SQLite has since reused.
     */
    fun saveSummary(ep: Episode, summary: String): Boolean =
        writableDatabase.update(
            "episodes", ContentValues().apply { put("summary", summary) },
            "id=? AND show_id=? AND guid=?", arrayOf("${ep.id}", "${ep.showId}", ep.guid),
        ) > 0
    fun setTranscriptionStatus(id: Long, status: TranscriptionStatus) = update(id) { put("transcription_status", status.name) }
    fun markPlayed(id: Long, played: Boolean) = update(id) {
        put("played", if (played) 1 else 0)
        if (played) put("played_at", System.currentTimeMillis()) else putNull("played_at")
    }

    private fun update(id: Long, f: ContentValues.() -> Unit) {
        writableDatabase.update("episodes", ContentValues().apply(f), "id=?", arrayOf("$id"))
    }

    /** Keep history and searchable text; only forget a file after it was actually removed. */
    @Synchronized
    fun deleteFile(e: Episode, automatic: Boolean = false): Boolean = PlaybackFiles.removeIfIdle(e.id) {
        val live = episode(e.id) ?: return@removeIfIdle true
        if (automatic && (live.kept || show(live.showId)?.autoDelete != true)) return@removeIfIdle false
        live.filePath?.let { path ->
            val file = File(path)
            // Only app-owned episode audio may be purged, even if a stored path is invalid.
            if (file.canonicalFile != Sync.episodeFile(context, live.id).canonicalFile) return@removeIfIdle false
            if (file.exists() && !file.delete()) return@removeIfIdle false
        }
        update(live.id) { putNull("file_path"); putNull("downloaded_at"); put("auto_download_blocked", 1) }
        true
    }

    @Synchronized
    fun deleteUnfinished(id: Long): Boolean = PlaybackFiles.removeIfIdle(id) {
        val ep = episode(id) ?: return@removeIfIdle false
        if (ep.kept || show(ep.showId)?.autoDelete != true) return@removeIfIdle false
        val file = File(Sync.episodeFile(context, id).path + ".part")
        file.isFile && file.delete()
    }

    // ---- search chunks -----------------------------------------------------------------------

    @Synchronized
    fun replaceChunks(episodeId: Long, chunks: List<Pair<Double, String>>, source: TextSource = TextSource.SHOW_NOTES) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("chunks", "episode_id=?", arrayOf("$episodeId"))
            for ((start, text) in chunks) {
                db.insert("chunks", null, ContentValues().apply {
                    put("episode_id", episodeId); put("start_s", start); put("text", text)
                })
            }
            val effectiveSource = if (chunks.isEmpty()) TextSource.NONE else source
            db.update(
                "episodes",
                ContentValues().apply {
                    put("has_transcript", if (chunks.isEmpty()) 0 else 1)
                    put("text_source", effectiveSource.name)
                },
                "id=?", arrayOf("$episodeId"),
            )
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** One row of searchable text, with the row id that ranking refers to. */
    data class ChunkText(val id: Long, val episodeId: Long, val text: String)

    /**
     * Searchable text a page at a time, ordered by episode and then row: rows after the
     * (episode, row) pair given, so a large library is never loaded at once.
     */
    fun chunkTextPage(afterEpisodeId: Long, afterId: Long, limit: Int): List<ChunkText> = readableDatabase.rawQuery(
        // A row value lets SQLite seek straight to the page in idx_chunks_ep (which ends in id) instead of scanning from the start.
        "SELECT id,episode_id,text FROM chunks WHERE (episode_id,id)>(?,?) ORDER BY episode_id,id LIMIT ?",
        arrayOf("$afterEpisodeId", "$afterId", "$limit"),
    ).use { c -> buildList { while (c.moveToNext()) add(ChunkText(c.getLong(0), c.getLong(1), c.getString(2))) } }

    /** The chunks with these row ids. */
    fun chunksById(ids: Collection<Long>): Map<Long, Chunk> {
        if (ids.isEmpty()) return emptyMap()
        return readableDatabase.rawQuery(
            "SELECT id,episode_id,start_s,text FROM chunks WHERE id IN (${ids.joinToString(",") { "?" }})",
            ids.map { "$it" }.toTypedArray(),
        ).use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), Chunk(c.getLong(1), c.getDouble(2), c.getString(3))) } }
    }

    /** Searchable episodes with these ids. */
    fun searchableById(ids: Collection<Long>): Map<Long, Episode> {
        if (ids.isEmpty()) return emptyMap()
        return query("has_transcript=1 AND id IN (${ids.joinToString(",") { "?" }})", ids.map { "$it" }.toTypedArray(), "id")
            .associateBy { it.id }
    }

    fun transcriptText(episodeId: Long): String = readableDatabase.rawQuery(
        "SELECT text FROM chunks WHERE episode_id=? ORDER BY id", arrayOf("$episodeId"),
    ).use { c -> buildString { while (c.moveToNext()) append(c.getString(0)).append('\n') } }

    companion object {
        @Volatile private var instance: Store? = null
        fun get(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext).also { instance = it }
        }
    }
}
