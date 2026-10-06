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
import app.recall.pods.policy.EpState
import java.io.File

/** All persistent state: subscriptions, episodes and the text chunks used for search. */
class Store private constructor(private val context: Context) :
    SQLiteOpenHelper(context, "recall-pods.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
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

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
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
        val cv = ContentValues().apply {
            put("title", feed.title); put("author", feed.author); put("feed_url", feedUrl)
            put("art_url", feed.artUrl); put("keep_latest", keepLatest); put("added_at", System.currentTimeMillis())
        }
        val id = writableDatabase.insertWithOnConflict("shows", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        val showId = if (id > 0) id else shows().first { it.feedUrl == feedUrl }.id
        upsertEpisodes(showId, feed)
        return showId
    }

    fun setPolicy(showId: Long, keepLatest: Int, autoDelete: Boolean) {
        writableDatabase.update(
            "shows",
            ContentValues().apply { put("keep_latest", keepLatest); put("auto_delete", if (autoDelete) 1 else 0) },
            "id=?", arrayOf("$showId"),
        )
    }

    /** Unsubscribing deletes the show, its episodes' rows and their audio files. */
    fun unsubscribe(showId: Long) {
        episodes(showId).forEach { deleteFile(it) }
        writableDatabase.delete("shows", "id=?", arrayOf("$showId"))
    }

    // ---- episodes ---------------------------------------------------------------------------

    private val epCols = "id,show_id,guid,title,pub_ts,audio_url,duration_s,description,art_url,file_path," +
        "played,played_at,kept,position_ms,transcript_url,has_transcript,summary"

    private fun epOf(c: Cursor) = Episode(
        id = c.getLong(0), showId = c.getLong(1), guid = c.getString(2), title = c.getString(3), pubTs = c.getLong(4),
        audioUrl = c.getString(5), durationS = c.getInt(6), description = c.getString(7), artUrl = c.getString(8),
        filePath = c.getString(9), played = c.getInt(10) == 1, playedAt = if (c.isNull(11)) null else c.getLong(11),
        kept = c.getInt(12) == 1, positionMs = c.getLong(13), transcriptUrl = c.getString(14),
        hasTranscript = c.getInt(15) == 1, summary = c.getString(16),
    )

    private fun query(where: String, args: Array<String>, order: String, limit: Int? = null): List<Episode> =
        readableDatabase.rawQuery(
            "SELECT $epCols FROM episodes WHERE $where ORDER BY $order" + (limit?.let { " LIMIT $it" } ?: ""), args,
        ).use { c -> buildList { while (c.moveToNext()) add(epOf(c)) } }

    fun episodes(showId: Long): List<Episode> = query("show_id=?", arrayOf("$showId"), "pub_ts DESC")
    fun episode(id: Long): Episode? = query("id=?", arrayOf("$id"), "id").firstOrNull()

    /** The home screen: what is on the phone (or about to be), newest first. */
    fun inbox(): List<Episode> = query("file_path IS NOT NULL OR (played=0 AND id IN (${latestIdsSql()}))", emptyArray(), "pub_ts DESC")

    /** Episodes whose text can be searched: anything with transcript chunks or show notes. */
    fun searchable(): List<Episode> = query("has_transcript=1", emptyArray(), "pub_ts DESC")

    private fun latestIdsSql() = """SELECT e.id FROM episodes e JOIN shows s ON s.id=e.show_id WHERE
        (SELECT COUNT(*) FROM episodes n WHERE n.show_id=e.show_id AND n.pub_ts>e.pub_ts) < s.keep_latest"""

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
                if (db.insertWithOnConflict("episodes", null, cv, SQLiteDatabase.CONFLICT_IGNORE) > 0) added++
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return added
    }

    fun states(showId: Long): List<EpState> = episodes(showId).map {
        EpState(it.id, it.pubTs, it.downloaded, it.played, it.playedAt, it.kept)
    }

    fun setFile(id: Long, path: String?) = update(id) { if (path == null) putNull("file_path") else put("file_path", path) }
    fun setKept(id: Long, kept: Boolean) = update(id) { put("kept", if (kept) 1 else 0) }
    fun setPosition(id: Long, ms: Long) = update(id) { put("position_ms", ms) }
    fun setSummary(id: Long, summary: String) = update(id) { put("summary", summary) }
    fun markPlayed(id: Long, played: Boolean) = update(id) {
        put("played", if (played) 1 else 0)
        if (played) put("played_at", System.currentTimeMillis()) else putNull("played_at")
    }

    private fun update(id: Long, f: ContentValues.() -> Unit) {
        writableDatabase.update("episodes", ContentValues().apply(f), "id=?", arrayOf("$id"))
    }

    /** Removes the audio file and the data derived from it; the episode row stays (it can come back). */
    fun deleteFile(e: Episode) {
        e.filePath?.let { runCatching { File(it).delete() } }
        setFile(e.id, null)
    }

    // ---- search chunks -----------------------------------------------------------------------

    @Synchronized
    fun replaceChunks(episodeId: Long, chunks: List<Pair<Double, String>>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("chunks", "episode_id=?", arrayOf("$episodeId"))
            for ((start, text) in chunks) {
                db.insert("chunks", null, ContentValues().apply {
                    put("episode_id", episodeId); put("start_s", start); put("text", text)
                })
            }
            db.update("episodes", ContentValues().apply { put("has_transcript", if (chunks.isEmpty()) 0 else 1) },
                "id=?", arrayOf("$episodeId"))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun allChunks(): List<Chunk> = readableDatabase.rawQuery(
        "SELECT episode_id,start_s,text FROM chunks ORDER BY episode_id,id", null,
    ).use { c -> buildList { while (c.moveToNext()) add(Chunk(c.getLong(0), c.getDouble(1), c.getString(2))) } }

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
