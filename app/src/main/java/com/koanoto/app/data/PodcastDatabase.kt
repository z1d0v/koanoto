package com.koanoto.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.koanoto.app.model.*

class PodcastDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION,
) {
    companion object {
        private const val DB_NAME = "koanoto.db"
        private const val DB_VERSION = 5
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE shows (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                feed_url TEXT NOT NULL UNIQUE,
                title TEXT NOT NULL,
                author TEXT NOT NULL DEFAULT '',
                description TEXT NOT NULL DEFAULT '',
                artwork_url TEXT NOT NULL DEFAULT '',
                website_url TEXT NOT NULL DEFAULT '',
                last_refreshed_at INTEGER NOT NULL DEFAULT 0,
                speed_override REAL,
                trim_silence_override INTEGER,
                voice_boost_override INTEGER,
                skip_intro_sec INTEGER NOT NULL DEFAULT 0,
                skip_outro_sec INTEGER NOT NULL DEFAULT 0,
                auto_queue_mode INTEGER NOT NULL DEFAULT 0,
                is_subscribed INTEGER NOT NULL DEFAULT 1,
                etag TEXT,
                last_modified TEXT,
                notify_new INTEGER NOT NULL DEFAULT 0,
                is_muted INTEGER NOT NULL DEFAULT 0,
                auth_username TEXT NOT NULL DEFAULT '',
                auth_password TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE episodes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                show_id INTEGER NOT NULL REFERENCES shows(id) ON DELETE CASCADE,
                guid TEXT NOT NULL,
                title TEXT NOT NULL,
                summary TEXT NOT NULL DEFAULT '',
                audio_url TEXT NOT NULL,
                episode_url TEXT NOT NULL DEFAULT '',
                artwork_url TEXT NOT NULL DEFAULT '',
                published_at INTEGER NOT NULL DEFAULT 0,
                duration_sec REAL NOT NULL DEFAULT 0,
                position_sec REAL NOT NULL DEFAULT 0,
                state INTEGER NOT NULL DEFAULT 0,
                is_favorite INTEGER NOT NULL DEFAULT 0,
                local_file_path TEXT,
                file_size_bytes INTEGER NOT NULL DEFAULT 0,
                chapters_json TEXT NOT NULL DEFAULT '',
                chapters_url TEXT,
                transcript_url TEXT,
                last_played_at INTEGER NOT NULL DEFAULT 0,
                UNIQUE(show_id, guid)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_episodes_show_pub ON episodes(show_id, published_at DESC)")
        db.execSQL("CREATE INDEX idx_episodes_state_pub ON episodes(state, published_at DESC)")

        db.execSQL(
            """
            CREATE TABLE queue_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                episode_id INTEGER NOT NULL UNIQUE REFERENCES episodes(id) ON DELETE CASCADE,
                sort_order INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_queue_order ON queue_items(sort_order ASC)")

        db.execSQL(
            """
            CREATE TABLE bookmarks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                episode_id INTEGER NOT NULL REFERENCES episodes(id) ON DELETE CASCADE,
                position_sec REAL NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_bookmarks_ep ON bookmarks(episode_id, position_sec ASC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching {
                db.execSQL("ALTER TABLE shows ADD COLUMN is_subscribed INTEGER NOT NULL DEFAULT 1")
            }
        }
        if (oldVersion < 3) {
            runCatching { db.execSQL("ALTER TABLE shows ADD COLUMN etag TEXT") }
            runCatching { db.execSQL("ALTER TABLE shows ADD COLUMN last_modified TEXT") }
        }
        if (oldVersion < 4) {
            runCatching { db.execSQL("ALTER TABLE shows ADD COLUMN notify_new INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE shows ADD COLUMN auth_username TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE shows ADD COLUMN auth_password TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE episodes ADD COLUMN episode_url TEXT NOT NULL DEFAULT ''") }
        }
        if (oldVersion < 5) {
            runCatching { db.execSQL("ALTER TABLE shows ADD COLUMN is_muted INTEGER NOT NULL DEFAULT 0") }
        }
    }

    // ---- Shows ----

    fun getAllShows(): List<PodcastShow> {
        val db = readableDatabase
        val sql = """
            SELECT s.*,
                   (SELECT COUNT(*) FROM episodes e WHERE e.show_id = s.id AND e.state IN (0, 1)) AS unplayed_count,
                   (SELECT COALESCE(MAX(e.published_at), 0) FROM episodes e WHERE e.show_id = s.id) AS latest_ep_at
            FROM shows s
            WHERE s.is_subscribed = 1
            ORDER BY s.id DESC
        """.trimIndent()
        return db.rawQuery(sql, null).use { c ->
            buildList {
                while (c.moveToNext()) add(cursorToShow(c))
            }
        }
    }

    fun getShowById(id: Long): PodcastShow? {
        val db = readableDatabase
        val sql = """
            SELECT s.*,
                   (SELECT COUNT(*) FROM episodes e WHERE e.show_id = s.id AND e.state IN (0, 1)) AS unplayed_count,
                   (SELECT COALESCE(MAX(e.published_at), 0) FROM episodes e WHERE e.show_id = s.id) AS latest_ep_at
            FROM shows s WHERE s.id = ?
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) cursorToShow(c) else null
        }
    }

    fun getShowByFeedUrl(feedUrl: String): PodcastShow? {
        val clean = feedUrl.trim()
        val db = readableDatabase
        val sql = """
            SELECT s.*,
                   (SELECT COUNT(*) FROM episodes e WHERE e.show_id = s.id AND e.state IN (0, 1)) AS unplayed_count,
                   (SELECT COALESCE(MAX(e.published_at), 0) FROM episodes e WHERE e.show_id = s.id) AS latest_ep_at
            FROM shows s WHERE s.feed_url = ?
        """.trimIndent()
        db.rawQuery(sql, arrayOf(clean)).use { c ->
            if (c.moveToFirst()) return cursorToShow(c)
        }
        val norm = FeedIdentity.normalizeUrl(clean)
        if (norm.isBlank()) return null
        return getAllShowsIncludingUnsubscribed().firstOrNull { (show, _) ->
            FeedIdentity.normalizeUrl(show.feedUrl) == norm
        }?.first
    }

    private fun getAllShowsIncludingUnsubscribed(): List<Pair<PodcastShow, Boolean>> {
        val sql = """
            SELECT s.*,
                   (SELECT COUNT(*) FROM episodes e WHERE e.show_id = s.id AND e.state IN (0, 1)) AS unplayed_count,
                   (SELECT COALESCE(MAX(e.published_at), 0) FROM episodes e WHERE e.show_id = s.id) AS latest_ep_at
            FROM shows s
            ORDER BY s.is_subscribed DESC, s.id ASC
        """.trimIndent()
        return readableDatabase.rawQuery(sql, null).use { c ->
            val subIdx = c.getColumnIndexOrThrow("is_subscribed")
            buildList {
                while (c.moveToNext()) {
                    add(cursorToShow(c) to (c.getInt(subIdx) != 0))
                }
            }
        }
    }

    fun findExistingShow(
        feedUrl: String,
        altFeedUrl: String? = null,
        title: String = "",
        author: String = "",
    ): Pair<PodcastShow, Boolean>? {
        val all = getAllShowsIncludingUnsubscribed()
        val normPrimary = FeedIdentity.normalizeUrl(feedUrl)
        val normAlt = altFeedUrl?.let { FeedIdentity.normalizeUrl(it) }.orEmpty()
        all.firstOrNull { (s, _) ->
            val sn = FeedIdentity.normalizeUrl(s.feedUrl)
            (normPrimary.isNotBlank() && sn == normPrimary) ||
                (normAlt.isNotBlank() && sn == normAlt)
        }?.let { return it }
        if (title.isNotBlank()) {
            all.firstOrNull { (s, _) ->
                FeedIdentity.sameShow(s.feedUrl, s.title, s.author, feedUrl, title, author)
            }?.let { return it }
        }
        return null
    }

    fun isShowSubscribed(feedUrl: String, title: String = "", author: String = ""): Boolean {
        return findExistingShow(feedUrl, title = title, author = author)?.second == true
    }

    fun upsertShow(
        show: PodcastShow,
        markSubscribed: Boolean = true,
        originalFeedUrl: String? = null,
    ): Long {
        val db = writableDatabase
        val existing = findExistingShow(show.feedUrl, originalFeedUrl, show.title, show.author)?.first
        return if (existing != null) {
            updateShowById(existing.id, show, markSubscribed)
            existing.id
        } else {
            val cv = ContentValues().apply {
                put("feed_url", show.feedUrl.trim())
                put("title", show.title)
                put("author", show.author)
                put("description", show.description)
                put("artwork_url", show.artworkUrl)
                put("website_url", show.websiteUrl)
                put("last_refreshed_at", System.currentTimeMillis())
                put("is_subscribed", if (markSubscribed) 1 else 0)
                if (show.authUsername.isNotBlank()) put("auth_username", show.authUsername)
                if (show.authPassword.isNotBlank()) put("auth_password", show.authPassword)
            }
            db.insert("shows", null, cv)
        }
    }

    fun updateShowById(showId: Long, show: PodcastShow, markSubscribed: Boolean = true) {
        val cv = ContentValues().apply {
            if (show.title.isNotBlank()) put("title", show.title)
            if (show.author.isNotBlank()) put("author", show.author)
            if (show.description.isNotBlank()) put("description", show.description)
            if (show.artworkUrl.isNotBlank()) put("artwork_url", show.artworkUrl)
            if (show.websiteUrl.isNotBlank()) put("website_url", show.websiteUrl)
            if (show.authUsername.isNotBlank()) put("auth_username", show.authUsername)
            if (show.authPassword.isNotBlank()) put("auth_password", show.authPassword)
            put("last_refreshed_at", System.currentTimeMillis())
            if (markSubscribed) put("is_subscribed", 1)
        }
        writableDatabase.update("shows", cv, "id = ?", arrayOf(showId.toString()))
    }

    /**
     * Merges any duplicate show rows (for example caused by feed redirects prior to canonical
     * deduplication), preserving listening progress, Saved queue items, and downloaded files.
     */
    fun deduplicateShows(): Int {
        val all = getAllShowsIncludingUnsubscribed()
        if (all.size < 2) return 0
        val kept = mutableListOf<Pair<PodcastShow, Boolean>>()
        var merged = 0
        val db = writableDatabase
        for (entry in all) {
            val (cand, candSub) = entry
            val matchIdx = kept.indexOfFirst { (k, _) ->
                FeedIdentity.sameShow(k.feedUrl, k.title, k.author, cand.feedUrl, cand.title, cand.author)
            }
            if (matchIdx < 0) {
                kept.add(entry)
                continue
            }
            val (keep, keepSub) = kept[matchIdx]
            db.beginTransaction()
            try {
                if (candSub && !keepSub) {
                    val subCv = ContentValues().apply { put("is_subscribed", 1) }
                    db.update("shows", subCv, "id = ?", arrayOf(keep.id.toString()))
                    kept[matchIdx] = keep to true
                }
                if (keep.artworkUrl.isBlank() && cand.artworkUrl.isNotBlank()) {
                    val artCv = ContentValues().apply { put("artwork_url", cand.artworkUrl) }
                    db.update("shows", artCv, "id = ?", arrayOf(keep.id.toString()))
                }
                val dupEps = getEpisodesForShow(cand.id)
                for (dupEp in dupEps) {
                    val existing = getEpisodeByShowAndGuid(keep.id, dupEp.guid)
                    if (existing == null) {
                        val moveCv = ContentValues().apply { put("show_id", keep.id) }
                        db.update("episodes", moveCv, "id = ?", arrayOf(dupEp.id.toString()))
                    } else {
                        val mergeCv = ContentValues()
                        if (existing.localFilePath.isNullOrBlank() && !dupEp.localFilePath.isNullOrBlank()) {
                            mergeCv.put("local_file_path", dupEp.localFilePath)
                            mergeCv.put("file_size_bytes", dupEp.fileSizeBytes)
                        }
                        if (dupEp.positionSec > existing.positionSec ||
                            (dupEp.state == EpisodeState.PLAYED && existing.state != EpisodeState.PLAYED)
                        ) {
                            mergeCv.put("position_sec", dupEp.positionSec)
                            mergeCv.put("state", dupEp.state.code)
                            mergeCv.put("last_played_at", maxOf(existing.lastPlayedAt, dupEp.lastPlayedAt))
                        }
                        if (mergeCv.size() > 0) {
                            db.update("episodes", mergeCv, "id = ?", arrayOf(existing.id.toString()))
                        }
                        val existingQueued = db.rawQuery(
                            "SELECT 1 FROM queue_items WHERE episode_id = ?",
                            arrayOf(existing.id.toString()),
                        ).use { it.moveToFirst() }
                        if (!existingQueued) {
                            val qCv = ContentValues().apply { put("episode_id", existing.id) }
                            db.update("queue_items", qCv, "episode_id = ?", arrayOf(dupEp.id.toString()))
                        } else {
                            db.delete("queue_items", "episode_id = ?", arrayOf(dupEp.id.toString()))
                        }
                        db.delete("episodes", "id = ?", arrayOf(dupEp.id.toString()))
                    }
                }
                db.delete("shows", "id = ?", arrayOf(cand.id.toString()))
                db.setTransactionSuccessful()
                merged++
            } finally {
                db.endTransaction()
            }
        }
        return merged
    }

    fun getShowHttpCache(showId: Long): Pair<String?, String?> {
        return readableDatabase.rawQuery(
            "SELECT etag, last_modified FROM shows WHERE id = ?",
            arrayOf(showId.toString()),
        ).use { c ->
            if (c.moveToFirst()) c.getString(0) to c.getString(1) else null to null
        }
    }

    fun updateShowHttpCache(showId: Long, etag: String?, lastModified: String?, redirectedFeedUrl: String? = null) {
        val cv = ContentValues().apply {
            if (!etag.isNullOrBlank()) put("etag", etag)
            if (!lastModified.isNullOrBlank()) put("last_modified", lastModified)
            put("last_refreshed_at", System.currentTimeMillis())
        }
        writableDatabase.update("shows", cv, "id = ?", arrayOf(showId.toString()))
        if (!redirectedFeedUrl.isNullOrBlank()) {
            runCatching {
                val urlCv = ContentValues().apply { put("feed_url", redirectedFeedUrl.trim()) }
                writableDatabase.update("shows", urlCv, "id = ?", arrayOf(showId.toString()))
            }
        }
    }

    fun getEpisodeByShowAndGuid(showId: Long, guid: String): Episode? {
        val sql = baseEpisodeSelect("e.show_id = ? AND e.guid = ?", "e.id ASC", limit = 1)
        return readableDatabase.rawQuery(sql, arrayOf(showId.toString(), guid)).use { c ->
            if (c.moveToFirst()) cursorToEpisode(c) else null
        }
    }

    fun updateShowSettings(
        showId: Long,
        speedOverride: Float?,
        skipIntroSec: Int,
        skipOutroSec: Int,
        autoQueueMode: AutoQueueMode,
        notifyNew: Boolean = false,
    ) {
        val cv = ContentValues().apply {
            if (speedOverride != null) put("speed_override", speedOverride) else putNull("speed_override")
            put("skip_intro_sec", skipIntroSec.coerceAtLeast(0))
            put("skip_outro_sec", skipOutroSec.coerceAtLeast(0))
            put("auto_queue_mode", autoQueueMode.code)
            put("notify_new", if (notifyNew) 1 else 0)
        }
        writableDatabase.update("shows", cv, "id = ?", arrayOf(showId.toString()))
    }

    fun setShowMuted(showId: Long, muted: Boolean) {
        val cv = ContentValues().apply { put("is_muted", if (muted) 1 else 0) }
        writableDatabase.update("shows", cv, "id = ?", arrayOf(showId.toString()))
    }

    fun unsubscribeShow(
        showId: Long,
        deleteSaved: Boolean,
        preserveEpisodeId: Long? = null,
    ): List<String> {
        val db = writableDatabase
        val keepIds = mutableSetOf<Long>()
        if (!deleteSaved) {
            db.rawQuery(
                "SELECT e.id FROM episodes e INNER JOIN queue_items q ON q.episode_id = e.id WHERE e.show_id = ?",
                arrayOf(showId.toString()),
            ).use { c ->
                while (c.moveToNext()) keepIds.add(c.getLong(0))
            }
        }
        if (preserveEpisodeId != null) {
            val belongs = db.rawQuery(
                "SELECT 1 FROM episodes WHERE id = ? AND show_id = ?",
                arrayOf(preserveEpisodeId.toString(), showId.toString()),
            ).use { it.moveToFirst() }
            if (belongs) keepIds.add(preserveEpisodeId)
        }

        val pathsToDelete = mutableListOf<String>()
        db.beginTransaction()
        try {
            if (deleteSaved) {
                db.execSQL(
                    "DELETE FROM queue_items WHERE episode_id IN (SELECT id FROM episodes WHERE show_id = ?)",
                    arrayOf(showId.toString()),
                )
            }
            if (keepIds.isEmpty()) {
                db.rawQuery(
                    "SELECT local_file_path FROM episodes WHERE show_id = ? AND local_file_path IS NOT NULL",
                    arrayOf(showId.toString()),
                ).use { c ->
                    while (c.moveToNext()) {
                        c.getString(0)?.takeIf { it.isNotBlank() }?.let { pathsToDelete.add(it) }
                    }
                }
                db.execSQL(
                    "DELETE FROM queue_items WHERE episode_id IN (SELECT id FROM episodes WHERE show_id = ?)",
                    arrayOf(showId.toString()),
                )
                db.delete("episodes", "show_id = ?", arrayOf(showId.toString()))
                db.delete("shows", "id = ?", arrayOf(showId.toString()))
            } else {
                val placeholders = keepIds.joinToString(",") { "?" }
                val args = arrayOf(showId.toString()) + keepIds.map { it.toString() }.toTypedArray()
                db.rawQuery(
                    "SELECT local_file_path FROM episodes WHERE show_id = ? AND id NOT IN ($placeholders) AND local_file_path IS NOT NULL",
                    args,
                ).use { c ->
                    while (c.moveToNext()) {
                        c.getString(0)?.takeIf { it.isNotBlank() }?.let { pathsToDelete.add(it) }
                    }
                }
                db.delete("episodes", "show_id = ? AND id NOT IN ($placeholders)", args)
                val cv = ContentValues().apply { put("is_subscribed", 0) }
                db.update("shows", cv, "id = ?", arrayOf(showId.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return pathsToDelete
    }

    fun deleteShow(showId: Long): List<String> = unsubscribeShow(showId, deleteSaved = true, preserveEpisodeId = null)

    /**
     * Persists a single episode from Discover without subscribing to its show (is_subscribed = 0
     * unless already subscribed), so it can be queued or played without appearing in Subs or Inbox.
     */
    fun upsertSingleDiscoverEpisode(show: PodcastShow, ep: Episode): Long {
        val alreadySub = isShowSubscribed(show.feedUrl, show.title, show.author)
        val showId = upsertShow(show, markSubscribed = alreadySub)
        val db = writableDatabase
        val existingId = db.rawQuery(
            "SELECT id FROM episodes WHERE show_id = ? AND guid = ?",
            arrayOf(showId.toString(), ep.guid),
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else -1L }
        if (existingId > 0L) return existingId

        val cv = ContentValues().apply {
            put("show_id", showId)
            put("guid", ep.guid)
            put("title", ep.title)
            put("summary", ep.summary)
            put("audio_url", ep.audioUrl)
            put("episode_url", ep.episodeUrl)
            put("artwork_url", ep.artworkUrl)
            put("published_at", ep.publishedAt)
            put("duration_sec", ep.durationSec)
            put("position_sec", 0.0)
            put("state", EpisodeState.NEW.code)
            put("is_favorite", 0)
            put("file_size_bytes", ep.fileSizeBytes)
            put("chapters_json", RssParser.serializeChapters(ep.chapters))
            put("chapters_url", ep.chaptersUrl)
            put("transcript_url", ep.transcriptUrl)
        }
        return db.insert("episodes", null, cv)
    }

    /**
     * Stores a sideloaded local audio file under a hidden internal show (is_subscribed = 0)
     * and places it directly in Saved (queue_items) so it never clutters Subs or Inbox.
     */
    fun insertLocalAudioEpisode(imported: ImportedLocalAudio): Episode {
        val showId = upsertShow(
            PodcastShow(
                feedUrl = LocalAudioImporter.LOCAL_FEED_URL,
                title = LocalAudioImporter.LOCAL_SHOW_TITLE,
                author = "",
                description = "Audio files imported from this device.",
            ),
            markSubscribed = false,
        )
        val cv = ContentValues().apply {
            put("show_id", showId)
            put("guid", imported.guid)
            put("title", imported.title)
            put("summary", if (imported.author.isNotBlank()) "Local audio · ${imported.author}" else "Local audio")
            put("audio_url", "file://${imported.localFilePath}")
            put("episode_url", "")
            put("artwork_url", imported.artworkUrl)
            put("published_at", System.currentTimeMillis())
            put("duration_sec", imported.durationSec)
            put("position_sec", 0.0)
            put("state", EpisodeState.NEW.code)
            put("is_favorite", 0)
            put("local_file_path", imported.localFilePath)
            put("file_size_bytes", imported.fileSizeBytes)
            put("chapters_json", "")
        }
        val epId = writableDatabase.insert("episodes", null, cv)
        addToQueue(epId, toFront = false)
        return getEpisodeById(epId)!!
    }

    fun deleteEpisode(episodeId: Long) {
        writableDatabase.delete("queue_items", "episode_id = ?", arrayOf(episodeId.toString()))
        writableDatabase.delete("episodes", "id = ?", arrayOf(episodeId.toString()))
    }

    // ---- Episodes ----

    fun upsertEpisodes(showId: Long, episodes: List<Episode>, isFirstImport: Boolean): List<Long> {
        val db = writableDatabase
        val newlyInserted = mutableListOf<Long>()
        db.beginTransaction()
        try {
            episodes.forEachIndexed { idx, ep ->
                val existingId = db.rawQuery(
                    "SELECT id FROM episodes WHERE show_id = ? AND guid = ?",
                    arrayOf(showId.toString(), ep.guid),
                ).use { c -> if (c.moveToFirst()) c.getLong(0) else -1L }

                if (existingId > 0L) {
                    val cv = ContentValues().apply {
                        put("title", ep.title)
                        put("summary", ep.summary)
                        put("audio_url", ep.audioUrl)
                        if (ep.episodeUrl.isNotBlank()) put("episode_url", ep.episodeUrl)
                        if (ep.artworkUrl.isNotBlank()) put("artwork_url", ep.artworkUrl)
                        if (ep.durationSec > 0.0) put("duration_sec", ep.durationSec)
                        if (ep.chapters.isNotEmpty()) put("chapters_json", RssParser.serializeChapters(ep.chapters))
                        if (!ep.chaptersUrl.isNullOrBlank()) put("chapters_url", ep.chaptersUrl)
                        if (!ep.transcriptUrl.isNullOrBlank()) put("transcript_url", ep.transcriptUrl)
                    }
                    db.update("episodes", cv, "id = ?", arrayOf(existingId.toString()))
                } else {
                    // On initial subscribe, keep top 3 episodes as NEW in Inbox, older backlog as ARCHIVED so Inbox stays calm.
                    val initialState = if (isFirstImport && idx >= 3) EpisodeState.ARCHIVED else EpisodeState.NEW
                    val cv = ContentValues().apply {
                        put("show_id", showId)
                        put("guid", ep.guid)
                        put("title", ep.title)
                        put("summary", ep.summary)
                        put("audio_url", ep.audioUrl)
                        put("episode_url", ep.episodeUrl)
                        put("artwork_url", ep.artworkUrl)
                        put("published_at", ep.publishedAt)
                        put("duration_sec", ep.durationSec)
                        put("position_sec", 0.0)
                        put("state", initialState.code)
                        put("is_favorite", 0)
                        put("file_size_bytes", ep.fileSizeBytes)
                        put("chapters_json", RssParser.serializeChapters(ep.chapters))
                        put("chapters_url", ep.chaptersUrl)
                        put("transcript_url", ep.transcriptUrl)
                    }
                    val inserted = db.insert("episodes", null, cv)
                    if (inserted > 0L && initialState == EpisodeState.NEW) {
                        newlyInserted.add(inserted)
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return newlyInserted
    }

    private fun baseEpisodeSelect(where: String, orderBy: String, limit: Int = 200): String = """
        SELECT e.*, s.title AS show_title, s.artwork_url AS show_artwork_url
        FROM episodes e
        INNER JOIN shows s ON s.id = e.show_id
        WHERE $where
        ORDER BY $orderBy
        LIMIT $limit
    """.trimIndent()

    fun getInboxEpisodes(): List<Episode> {
        val sql = baseEpisodeSelect(
            "s.is_subscribed = 1 AND s.is_muted = 0 AND e.state IN (0, 1) AND e.id NOT IN (SELECT episode_id FROM queue_items)",
            "e.published_at DESC",
            limit = 150,
        )
        return readableDatabase.rawQuery(sql, null).use { c ->
            buildList { while (c.moveToNext()) add(cursorToEpisode(c)) }
        }
    }

    fun getEpisodesByFilter(filter: InboxFilter): List<Episode> {
        val sql = when (filter) {
            InboxFilter.NEW -> baseEpisodeSelect("e.state = 0", "e.published_at DESC")
            InboxFilter.DOWNLOADED -> baseEpisodeSelect("e.local_file_path IS NOT NULL AND e.local_file_path != ''", "e.published_at DESC")
            InboxFilter.IN_PROGRESS -> baseEpisodeSelect("e.state = 1", "e.last_played_at DESC, e.published_at DESC")
            InboxFilter.FAVORITES -> baseEpisodeSelect("e.is_favorite = 1", "e.published_at DESC")
        }
        return readableDatabase.rawQuery(sql, null).use { c ->
            buildList { while (c.moveToNext()) add(cursorToEpisode(c)) }
        }
    }

    fun getEpisodesForShow(showId: Long): List<Episode> {
        val sql = baseEpisodeSelect("e.show_id = ?", "e.published_at DESC", limit = 300)
        return readableDatabase.rawQuery(sql, arrayOf(showId.toString())).use { c ->
            buildList { while (c.moveToNext()) add(cursorToEpisode(c)) }
        }
    }

    fun getRecentlyPlayed(limit: Int = 5, maxAgeDays: Long = 3L): List<Episode> {
        val cutoffMs = System.currentTimeMillis() - maxAgeDays * 86_400_000L
        val sql = baseEpisodeSelect("e.last_played_at >= ?", "e.last_played_at DESC", limit = limit)
        return readableDatabase.rawQuery(sql, arrayOf(cutoffMs.toString())).use { c ->
            buildList { while (c.moveToNext()) add(cursorToEpisode(c)) }
        }
    }

    fun getEpisodeById(id: Long): Episode? {
        val sql = baseEpisodeSelect("e.id = ?", "e.id ASC", limit = 1)
        return readableDatabase.rawQuery(sql, arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) cursorToEpisode(c) else null
        }
    }

    fun updateEpisodeProgress(episodeId: Long, positionSec: Double, durationSec: Double, state: EpisodeState? = null) {
        val cv = ContentValues().apply {
            put("position_sec", positionSec.coerceAtLeast(0.0))
            if (durationSec > 0.0) put("duration_sec", durationSec)
            put("last_played_at", System.currentTimeMillis())
            if (state != null) put("state", state.code)
        }
        writableDatabase.update("episodes", cv, "id = ?", arrayOf(episodeId.toString()))
    }

    fun updateEpisodeState(episodeId: Long, state: EpisodeState) {
        val cv = ContentValues().apply { put("state", state.code) }
        writableDatabase.update("episodes", cv, "id = ?", arrayOf(episodeId.toString()))
    }

    fun toggleFavorite(episodeId: Long): Boolean {
        val cur = getEpisodeById(episodeId)?.isFavorite ?: false
        val next = !cur
        val cv = ContentValues().apply { put("is_favorite", if (next) 1 else 0) }
        writableDatabase.update("episodes", cv, "id = ?", arrayOf(episodeId.toString()))
        return next
    }

    fun updateLocalFile(episodeId: Long, path: String?, sizeBytes: Long) {
        val cv = ContentValues().apply {
            if (path != null) put("local_file_path", path) else putNull("local_file_path")
            if (sizeBytes > 0L) put("file_size_bytes", sizeBytes)
        }
        writableDatabase.update("episodes", cv, "id = ?", arrayOf(episodeId.toString()))
    }

    fun updateChapters(episodeId: Long, chapters: List<Chapter>) {
        val cv = ContentValues().apply {
            put("chapters_json", RssParser.serializeChapters(chapters))
        }
        writableDatabase.update("episodes", cv, "id = ?", arrayOf(episodeId.toString()))
    }

    fun getTotalDownloadedBytes(): Long {
        return readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(file_size_bytes), 0) FROM episodes WHERE local_file_path IS NOT NULL AND local_file_path != ''",
            null,
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
    }

    fun getAllDownloadedEpisodes(): List<Episode> = getEpisodesByFilter(InboxFilter.DOWNLOADED)

    fun getDownloadedEpisodesBySize(): List<Episode> {
        val sql = baseEpisodeSelect(
            "e.local_file_path IS NOT NULL AND e.local_file_path != ''",
            "e.file_size_bytes DESC, e.published_at DESC",
            limit = 300,
        )
        return readableDatabase.rawQuery(sql, null).use { c ->
            buildList { while (c.moveToNext()) add(cursorToEpisode(c)) }
        }
    }

    // ---- Queue ----

    fun getQueue(): List<QueueEntry> {
        val sql = """
            SELECT q.id AS q_id, q.sort_order AS q_order,
                   e.*, s.title AS show_title, s.artwork_url AS show_artwork_url
            FROM queue_items q
            INNER JOIN episodes e ON e.id = q.episode_id
            INNER JOIN shows s ON s.id = e.show_id
            ORDER BY q.sort_order ASC
        """.trimIndent()
        return readableDatabase.rawQuery(sql, null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        QueueEntry(
                            queueId = c.getLong(c.getColumnIndexOrThrow("q_id")),
                            sortOrder = c.getInt(c.getColumnIndexOrThrow("q_order")),
                            episode = cursorToEpisode(c),
                        )
                    )
                }
            }
        }
    }

    fun addToQueue(episodeId: Long, toFront: Boolean) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("queue_items", "episode_id = ?", arrayOf(episodeId.toString()))
            if (toFront) {
                db.execSQL("UPDATE queue_items SET sort_order = sort_order + 1")
                val cv = ContentValues().apply {
                    put("episode_id", episodeId)
                    put("sort_order", 0)
                }
                db.insert("queue_items", null, cv)
            } else {
                val maxOrder = db.rawQuery("SELECT COALESCE(MAX(sort_order), -1) FROM queue_items", null)
                    .use { c -> if (c.moveToFirst()) c.getInt(0) else -1 }
                val cv = ContentValues().apply {
                    put("episode_id", episodeId)
                    put("sort_order", maxOrder + 1)
                }
                db.insert("queue_items", null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun removeFromQueue(episodeId: Long) {
        writableDatabase.delete("queue_items", "episode_id = ?", arrayOf(episodeId.toString()))
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val current = getQueue().toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        val db = writableDatabase
        db.beginTransaction()
        try {
            current.forEachIndexed { idx, entry ->
                val cv = ContentValues().apply { put("sort_order", idx) }
                db.update("queue_items", cv, "id = ?", arrayOf(entry.queueId.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clearQueue() {
        writableDatabase.delete("queue_items", null, null)
    }

    // ---- Bookmarks ----

    fun getBookmarks(episodeId: Long): List<Bookmark> {
        return readableDatabase.rawQuery(
            "SELECT * FROM bookmarks WHERE episode_id = ? ORDER BY position_sec ASC",
            arrayOf(episodeId.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Bookmark(
                            id = c.getLong(c.getColumnIndexOrThrow("id")),
                            episodeId = c.getLong(c.getColumnIndexOrThrow("episode_id")),
                            positionSec = c.getDouble(c.getColumnIndexOrThrow("position_sec")),
                            note = c.getString(c.getColumnIndexOrThrow("note")).orEmpty(),
                            createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
                        )
                    )
                }
            }
        }
    }

    fun addBookmark(episodeId: Long, positionSec: Double, note: String): Long {
        val cv = ContentValues().apply {
            put("episode_id", episodeId)
            put("position_sec", positionSec.coerceAtLeast(0.0))
            put("note", note.trim())
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("bookmarks", null, cv)
    }

    fun deleteBookmark(bookmarkId: Long) {
        writableDatabase.delete("bookmarks", "id = ?", arrayOf(bookmarkId.toString()))
    }

    // ---- Cursor mappers ----

    private fun cursorToShow(c: Cursor): PodcastShow {
        val speedIdx = c.getColumnIndexOrThrow("speed_override")
        val trimIdx = c.getColumnIndexOrThrow("trim_silence_override")
        val boostIdx = c.getColumnIndexOrThrow("voice_boost_override")
        val notifyIdx = c.getColumnIndex("notify_new")
        val mutedIdx = c.getColumnIndex("is_muted")
        val authUserIdx = c.getColumnIndex("auth_username")
        val authPassIdx = c.getColumnIndex("auth_password")
        return PodcastShow(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            feedUrl = c.getString(c.getColumnIndexOrThrow("feed_url")),
            title = c.getString(c.getColumnIndexOrThrow("title")),
            author = c.getString(c.getColumnIndexOrThrow("author")).orEmpty(),
            description = c.getString(c.getColumnIndexOrThrow("description")).orEmpty(),
            artworkUrl = c.getString(c.getColumnIndexOrThrow("artwork_url")).orEmpty(),
            websiteUrl = c.getString(c.getColumnIndexOrThrow("website_url")).orEmpty(),
            lastRefreshedAt = c.getLong(c.getColumnIndexOrThrow("last_refreshed_at")),
            speedOverride = if (c.isNull(speedIdx)) null else c.getFloat(speedIdx),
            trimSilenceOverride = if (c.isNull(trimIdx)) null else c.getInt(trimIdx) != 0,
            voiceBoostOverride = if (c.isNull(boostIdx)) null else c.getInt(boostIdx) != 0,
            skipIntroSec = c.getInt(c.getColumnIndexOrThrow("skip_intro_sec")),
            skipOutroSec = c.getInt(c.getColumnIndexOrThrow("skip_outro_sec")),
            autoQueueMode = AutoQueueMode.fromCode(c.getInt(c.getColumnIndexOrThrow("auto_queue_mode"))),
            notifyNew = if (notifyIdx >= 0) c.getInt(notifyIdx) != 0 else false,
            isMuted = if (mutedIdx >= 0) c.getInt(mutedIdx) != 0 else false,
            authUsername = if (authUserIdx >= 0) c.getString(authUserIdx).orEmpty() else "",
            authPassword = if (authPassIdx >= 0) c.getString(authPassIdx).orEmpty() else "",
            unplayedCount = c.getInt(c.getColumnIndexOrThrow("unplayed_count")),
            latestEpisodeAt = c.getLong(c.getColumnIndexOrThrow("latest_ep_at")),
        )
    }

    private fun cursorToEpisode(c: Cursor): Episode {
        val localIdx = c.getColumnIndexOrThrow("local_file_path")
        val chapUrlIdx = c.getColumnIndexOrThrow("chapters_url")
        val transUrlIdx = c.getColumnIndexOrThrow("transcript_url")
        val epUrlIdx = c.getColumnIndex("episode_url")
        return Episode(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            showId = c.getLong(c.getColumnIndexOrThrow("show_id")),
            showTitle = c.getString(c.getColumnIndexOrThrow("show_title")).orEmpty(),
            showArtworkUrl = c.getString(c.getColumnIndexOrThrow("show_artwork_url")).orEmpty(),
            guid = c.getString(c.getColumnIndexOrThrow("guid")),
            title = c.getString(c.getColumnIndexOrThrow("title")),
            summary = c.getString(c.getColumnIndexOrThrow("summary")).orEmpty(),
            audioUrl = c.getString(c.getColumnIndexOrThrow("audio_url")),
            episodeUrl = if (epUrlIdx >= 0) c.getString(epUrlIdx).orEmpty() else "",
            artworkUrl = c.getString(c.getColumnIndexOrThrow("artwork_url")).orEmpty(),
            publishedAt = c.getLong(c.getColumnIndexOrThrow("published_at")),
            durationSec = c.getDouble(c.getColumnIndexOrThrow("duration_sec")),
            positionSec = c.getDouble(c.getColumnIndexOrThrow("position_sec")),
            state = EpisodeState.fromCode(c.getInt(c.getColumnIndexOrThrow("state"))),
            isFavorite = c.getInt(c.getColumnIndexOrThrow("is_favorite")) != 0,
            localFilePath = if (c.isNull(localIdx)) null else c.getString(localIdx),
            fileSizeBytes = c.getLong(c.getColumnIndexOrThrow("file_size_bytes")),
            chapters = RssParser.deserializeChapters(c.getString(c.getColumnIndexOrThrow("chapters_json"))),
            chaptersUrl = if (c.isNull(chapUrlIdx)) null else c.getString(chapUrlIdx),
            transcriptUrl = if (c.isNull(transUrlIdx)) null else c.getString(transUrlIdx),
            lastPlayedAt = c.getLong(c.getColumnIndexOrThrow("last_played_at")),
        )
    }
}
