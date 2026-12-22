package com.koanoto.app.data

import com.koanoto.app.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RefreshResult(
    val totalNew: Int,
    val notifiedShows: List<Pair<PodcastShow, List<Episode>>> = emptyList(),
    val succeededShows: Int = 0,
)

class PodcastRepository(
    val db: PodcastDatabase,
    val directory: DirectoryClient,
    val downloader: DownloadManager,
) {
    suspend fun previewFeed(
        feedUrl: String,
        authUsername: String = "",
        authPassword: String = "",
    ): ParsedFeed = withContext(Dispatchers.IO) {
        val cleanUrl = feedUrl.trim()
        val xml = directory.fetchFeedXml(cleanUrl, authUsername, authPassword)
        RssParser.parse(cleanUrl, xml)
    }

    suspend fun resolveLinkToDirectoryItem(rawInput: String): DirectoryPodcast = withContext(Dispatchers.IO) {
        val resolved = FeedLinkResolver.resolve(rawInput, directory)
        val parsed = if (resolved.prefetched != null) {
            RssParser.parse(resolved.feedUrl, resolved.prefetched.xml)
        } else {
            val xml = directory.fetchFeedXml(resolved.feedUrl)
            RssParser.parse(resolved.feedUrl, xml)
        }
        DirectoryPodcast(
            title = parsed.show.title.ifBlank { resolved.titleHint.ifBlank { resolved.feedUrl } },
            author = parsed.show.author.ifBlank { resolved.authorHint },
            feedUrl = parsed.show.feedUrl.ifBlank { resolved.feedUrl },
            artworkUrl = parsed.show.artworkUrl.ifBlank { resolved.fallbackArtworkUrl },
            episodeCount = parsed.episodes.size,
        )
    }

    suspend fun subscribe(
        feedUrl: String,
        fallbackArtworkUrl: String = "",
        queueLatest: Boolean = true,
        authUsername: String = "",
        authPassword: String = "",
    ): PodcastShow = withContext(Dispatchers.IO) {
        val resolved = FeedLinkResolver.resolve(feedUrl, directory, authUsername, authPassword)
        val cleanUrl = resolved.feedUrl
        val res = resolved.prefetched
            ?: (directory.fetchFeedConditional(cleanUrl, null, null, authUsername, authPassword) as FeedFetchResult.Success)
        val parsed = RssParser.parse(res.finalUrl ?: cleanUrl, res.xml)
        val mergedFallbackArt = fallbackArtworkUrl.ifBlank { resolved.fallbackArtworkUrl }
        val baseShow = parsed.show.copy(
            artworkUrl = parsed.show.artworkUrl.ifBlank { mergedFallbackArt },
            authUsername = authUsername.trim(),
            authPassword = authPassword,
        )
        val existingEntry = db.findExistingShow(
            feedUrl = baseShow.feedUrl,
            altFeedUrl = cleanUrl,
            title = baseShow.title,
            author = baseShow.author,
        )
        val wasSubscribed = existingEntry?.second == true
        val showId = if (existingEntry != null) {
            db.updateShowById(existingEntry.first.id, baseShow, markSubscribed = true)
            existingEntry.first.id
        } else {
            db.upsertShow(baseShow, markSubscribed = true, originalFeedUrl = cleanUrl)
        }
        db.updateShowHttpCache(showId, res.etag, res.lastModified, res.finalUrl)
        val sortedEps = parsed.episodes.sortedByDescending { it.publishedAt }
        val inserted = db.upsertEpisodes(showId, sortedEps, isFirstImport = !wasSubscribed)

        val show = db.getShowById(showId)!!
        if (!wasSubscribed) {
            if (queueLatest) {
                db.getEpisodesForShow(showId).firstOrNull()?.let { latest ->
                    db.addToQueue(latest.id, toFront = false)
                }
            }
        } else if (inserted.isNotEmpty() && show.autoQueueMode != AutoQueueMode.INBOX_ONLY) {
            val toFront = show.autoQueueMode == AutoQueueMode.ADD_TO_FRONT
            inserted.reversed().forEach { epId -> db.addToQueue(epId, toFront = toFront) }
        }
        AppLog.i("Repo", "Subscribed to ${show.title} (${sortedEps.size} eps, existing=$wasSubscribed)")
        show
    }

    suspend fun queueDiscoverEpisode(show: PodcastShow, episode: Episode): Episode = withContext(Dispatchers.IO) {
        val epId = db.upsertSingleDiscoverEpisode(show, episode)
        db.addToQueue(epId, toFront = false)
        db.getEpisodeById(epId) ?: episode.copy(id = epId)
    }

    suspend fun saveDiscoverEpisodeForPlay(show: PodcastShow, episode: Episode): Episode = withContext(Dispatchers.IO) {
        val epId = db.upsertSingleDiscoverEpisode(show, episode)
        db.getEpisodeById(epId) ?: episode.copy(id = epId)
    }

    suspend fun refreshShow(showId: Long): List<Episode> = withContext(Dispatchers.IO) {
        val show = db.getShowById(showId) ?: return@withContext emptyList()
        val (etag, lastMod) = db.getShowHttpCache(showId)
        val res = directory.fetchFeedConditional(
            feedUrl = show.feedUrl,
            etag = etag,
            lastModified = lastMod,
            authUsername = show.authUsername,
            authPassword = show.authPassword,
        )
        if (res is FeedFetchResult.NotModified) {
            db.updateShowHttpCache(showId, etag, lastMod)
            return@withContext emptyList()
        }
        val ok = res as FeedFetchResult.Success
        val parsed = RssParser.parse(ok.finalUrl ?: show.feedUrl, ok.xml)
        db.updateShowById(showId, parsed.show, markSubscribed = true)
        db.updateShowHttpCache(showId, ok.etag, ok.lastModified, ok.finalUrl)
        val inserted = db.upsertEpisodes(showId, parsed.episodes.sortedByDescending { it.publishedAt }, isFirstImport = false)
        if (!show.isMuted && inserted.isNotEmpty() && show.autoQueueMode != AutoQueueMode.INBOX_ONLY) {
            val toFront = show.autoQueueMode == AutoQueueMode.ADD_TO_FRONT
            inserted.reversed().forEach { epId -> db.addToQueue(epId, toFront = toFront) }
        }
        inserted.mapNotNull { db.getEpisodeById(it) }
    }

    suspend fun refreshAllShowsDetailed(): RefreshResult = withContext(Dispatchers.IO) {
        val shows = db.getAllShows()
        var totalNew = 0
        var succeeded = 0
        val notified = mutableListOf<Pair<PodcastShow, List<Episode>>>()
        for (show in shows) {
            runCatching {
                val newEps = refreshShow(show.id)
                succeeded++
                if (!show.isMuted) {
                    totalNew += newEps.size
                    if (newEps.isNotEmpty() && show.notifyNew) {
                        notified.add(show to newEps)
                    }
                }
            }.onFailure { AppLog.w("Refresh", "Failed ${show.title}: ${it.message}") }
        }
        AppLog.i("Refresh", "Checked ${shows.size} shows ($succeeded ok), $totalNew new")
        RefreshResult(totalNew = totalNew, notifiedShows = notified, succeededShows = succeeded)
    }

    suspend fun refreshAllShows(): Int = refreshAllShowsDetailed().totalNew

    suspend fun autoDownloadSavedIfWifi(): Int = withContext(Dispatchers.IO) {
        if (!downloader.isOnUnmeteredWifi()) return@withContext 0
        val pending = db.getQueue().map { it.episode }.filter { !it.isDownloaded }
        var count = 0
        for (ep in pending) {
            runCatching {
                downloadEpisode(ep)
                count++
            }
        }
        count
    }

    suspend fun unsubscribe(
        showId: Long,
        deleteSaved: Boolean = false,
        preserveEpisodeId: Long? = null,
    ) = withContext(Dispatchers.IO) {
        val paths = db.unsubscribeShow(showId, deleteSaved = deleteSaved, preserveEpisodeId = preserveEpisodeId)
        paths.forEach { downloader.deleteFile(it) }
    }

    suspend fun downloadEpisode(episode: Episode): Episode = withContext(Dispatchers.IO) {
        val show = db.getShowById(episode.showId)
        val (path, size) = downloader.downloadEpisode(
            episode = episode,
            authUsername = show?.authUsername.orEmpty(),
            authPassword = show?.authPassword.orEmpty(),
        )
        db.updateLocalFile(episode.id, path, size)
        db.getEpisodeById(episode.id) ?: episode.copy(localFilePath = path, fileSizeBytes = size)
    }

    suspend fun deleteDownload(episode: Episode) = withContext(Dispatchers.IO) {
        downloader.deleteFile(episode.localFilePath)
        if (episode.audioUrl.startsWith("file://")) {
            if (episode.artworkUrl.startsWith("file://")) {
                downloader.deleteFile(episode.artworkUrl.removePrefix("file://"))
            }
            db.deleteEpisode(episode.id)
        } else {
            db.updateLocalFile(episode.id, null, episode.fileSizeBytes)
        }
    }

    suspend fun clearAllDownloads(): Int = withContext(Dispatchers.IO) {
        val all = db.getAllDownloadedEpisodes().filter { !it.audioUrl.startsWith("file://") }
        all.forEach { ep ->
            downloader.deleteFile(ep.localFilePath)
            db.updateLocalFile(ep.id, null, ep.fileSizeBytes)
        }
        all.size
    }

    suspend fun importOpml(xml: String): Int = withContext(Dispatchers.IO) {
        val feeds = OpmlCodec.parse(xml)
        var added = 0
        for (feed in feeds) {
            if (!db.isShowSubscribed(feed.feedUrl)) {
                runCatching {
                    subscribe(feed.feedUrl, queueLatest = false)
                    added++
                }
            }
        }
        added
    }

    fun exportOpml(): String = OpmlCodec.export(db.getAllShows())

    fun exportBackupJson(settingsStore: SettingsStore): String = BackupCodec.exportJson(db, settingsStore)

    suspend fun importBackupJson(json: String, settingsStore: SettingsStore): Int = withContext(Dispatchers.IO) {
        val parsed = BackupCodec.parseJson(json)
        parsed.settingsJson?.let { s ->
            settingsStore.update { cur ->
                cur.copy(
                    themeMode = ThemeMode.fromId(s.optString("themeMode", cur.themeMode.id)),
                    artworkPreference = ArtworkPreference.fromId(s.optString("artworkPreference", cur.artworkPreference.id)),
                    matchCoverBackground = s.optBoolean("matchCoverBackground", cur.matchCoverBackground),
                    subsSortOrder = SubsSortOrder.fromId(s.optString("subsSortOrder", cur.subsSortOrder.id)),
                    savedSortOrder = SavedSortOrder.fromId(s.optString("savedSortOrder", cur.savedSortOrder.id)),
                    defaultSpeed = s.optDouble("defaultSpeed", cur.defaultSpeed.toDouble()).toFloat().coerceIn(0.5f, 3.0f),
                    skipBackSec = s.optInt("skipBackSec", cur.skipBackSec).coerceIn(5, 60),
                    skipForwardSec = s.optInt("skipForwardSec", cur.skipForwardSec).coerceIn(5, 90),
                    smartRewind = s.optBoolean("smartRewind", cur.smartRewind),
                    volumeLeveling = s.optBoolean("volumeLeveling", cur.volumeLeveling),
                    autoDeletePlayed = s.optBoolean("autoDeletePlayed", cur.autoDeletePlayed),
                    autoDownloadSaved = s.optBoolean("autoDownloadSaved", cur.autoDownloadSaved),
                    backgroundRefresh = s.optBoolean("backgroundRefresh", cur.backgroundRefresh),
                )
            }
        }
        var restoredShows = 0
        for (entry in parsed.shows) {
            runCatching {
                val show = subscribe(entry.feedUrl, fallbackArtworkUrl = entry.artworkUrl, queueLatest = false)
                db.updateShowSettings(
                    showId = show.id,
                    speedOverride = entry.speedOverride,
                    skipIntroSec = entry.skipIntroSec,
                    skipOutroSec = entry.skipOutroSec,
                    autoQueueMode = AutoQueueMode.fromCode(entry.autoQueueMode),
                )
                if (entry.isMuted) db.setShowMuted(show.id, true)
                entry.progress.forEach { p ->
                    val ep = db.getEpisodeByShowAndGuid(show.id, p.guid)
                    if (ep != null) {
                        db.updateEpisodeProgress(ep.id, p.pos, p.dur, EpisodeState.fromCode(p.stateCode))
                    }
                }
                restoredShows++
            }
        }
        parsed.saved.forEach { s ->
            val show = db.getShowByFeedUrl(s.feedUrl) ?: return@forEach
            val ep = db.getEpisodeByShowAndGuid(show.id, s.guid) ?: return@forEach
            db.addToQueue(ep.id, toFront = false)
        }
        restoredShows
    }
}
