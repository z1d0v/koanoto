package com.koanoto.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.koanoto.app.PodcastApplication
import com.koanoto.app.data.AppLog
import com.koanoto.app.data.FeedLinkResolver
import com.koanoto.app.data.LocalAudioImporter
import com.koanoto.app.data.LocalSpellChecker
import com.koanoto.app.data.ParsedFeed
import com.koanoto.app.model.*
import com.koanoto.app.playback.FeedSyncJobService
import com.koanoto.app.playback.PlaybackState
import com.koanoto.app.playback.PodcastMediaService
import com.koanoto.app.theme.CoverBackgroundPair
import com.koanoto.app.theme.CoverSpotlight
import com.koanoto.app.widget.KoanotoWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class ToastMessage(
    val text: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

data class DiscoverPreviewState(
    val item: DirectoryPodcast,
    val loading: Boolean = true,
    val parsed: ParsedFeed? = null,
    val error: String? = null,
)

class PodcastViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PodcastApplication
    private val repo = app.repository
    private val db = app.database
    private val settingsStore = app.settingsStore
    private val player = app.player

    val settings: StateFlow<AppSettings> = settingsStore.settings
    val recentSearches: StateFlow<List<String>> = settingsStore.recentSearches
    val playback: StateFlow<PlaybackState> = player.state
    val downloadProgress: StateFlow<Map<Long, Float>> = app.downloadManager.progress

    private val _activeTab = MutableStateFlow(AppTab.INBOX)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _tabReselectTick = MutableStateFlow(0)
    val tabReselectTick: StateFlow<Int> = _tabReselectTick.asStateFlow()

    private val _inboxEpisodes = MutableStateFlow<List<Episode>>(emptyList())
    val inboxEpisodes: StateFlow<List<Episode>> = _inboxEpisodes.asStateFlow()

    private val _queue = MutableStateFlow<List<QueueEntry>>(emptyList())
    val queue: StateFlow<List<QueueEntry>> = _queue.asStateFlow()

    private val _queuedEpisodeIds = MutableStateFlow<Set<Long>>(emptySet())
    val queuedEpisodeIds: StateFlow<Set<Long>> = _queuedEpisodeIds.asStateFlow()

    private val _queuedGuids = MutableStateFlow<Set<String>>(emptySet())
    val queuedGuids: StateFlow<Set<String>> = _queuedGuids.asStateFlow()

    private val _shows = MutableStateFlow<List<PodcastShow>>(emptyList())
    val shows: StateFlow<List<PodcastShow>> = _shows.asStateFlow()

    private val _recentlyPlayed = MutableStateFlow<List<Episode>>(emptyList())
    val recentlyPlayed: StateFlow<List<Episode>> = _recentlyPlayed.asStateFlow()

    private val _selectedShow = MutableStateFlow<PodcastShow?>(null)
    val selectedShow: StateFlow<PodcastShow?> = _selectedShow.asStateFlow()

    private val _selectedShowEpisodes = MutableStateFlow<List<Episode>>(emptyList())
    val selectedShowEpisodes: StateFlow<List<Episode>> = _selectedShowEpisodes.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<DirectoryPodcast>>(emptyList())
    val searchResults: StateFlow<List<DirectoryPodcast>> = _searchResults.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private val _discoverPreview = MutableStateFlow<DiscoverPreviewState?>(null)
    val discoverPreview: StateFlow<DiscoverPreviewState?> = _discoverPreview.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _downloadingAllSaved = MutableStateFlow(false)
    val downloadingAllSaved: StateFlow<Boolean> = _downloadingAllSaved.asStateFlow()

    private val _subscribingUrls = MutableStateFlow<Set<String>>(emptySet())
    val subscribingUrls: StateFlow<Set<String>> = _subscribingUrls.asStateFlow()

    private val _playerExpanded = MutableStateFlow(false)
    val playerExpanded: StateFlow<Boolean> = _playerExpanded.asStateFlow()

    private val _settingsOpen = MutableStateFlow(false)
    val settingsOpen: StateFlow<Boolean> = _settingsOpen.asStateFlow()

    private val _coverBackground = MutableStateFlow<CoverBackgroundPair?>(null)
    val coverBackground: StateFlow<CoverBackgroundPair?> = _coverBackground.asStateFlow()

    private val _downloadedBytes = MutableStateFlow(0L)
    val downloadedBytes: StateFlow<Long> = _downloadedBytes.asStateFlow()

    private val _downloadedEpisodes = MutableStateFlow<List<Episode>>(emptyList())
    val downloadedEpisodes: StateFlow<List<Episode>> = _downloadedEpisodes.asStateFlow()

    private val _toast = MutableStateFlow<ToastMessage?>(null)
    val toast: StateFlow<ToastMessage?> = _toast.asStateFlow()

    private var toastJob: Job? = null
    private var previewJob: Job? = null
    private var searchJob: Job? = null
    private var refreshInFlight: Boolean = false
    private var lastArtUrl: String = ""
    private var cachedArtBitmap: Bitmap? = null

    init {
        wirePlaybackCallbacks()
        viewModelScope.launch {
            val merged = withContext(Dispatchers.IO) { db.deduplicateShows() }
            if (merged > 0) AppLog.i("DB", "Merged $merged duplicate show(s)")
            reloadAll()
            restoreLastEpisodeOnColdStart()
        }
        healMissingArtworkOnStartup()
    }

    private fun restoreLastEpisodeOnColdStart() {
        val lastId = settingsStore.lastEpisodeId
        if (lastId <= 0L || player.state.value.active) return
        viewModelScope.launch {
            val ep = withContext(Dispatchers.IO) { db.getEpisodeById(lastId) } ?: return@launch
            if (ep.state == EpisodeState.PLAYED) return@launch
            val show = withContext(Dispatchers.IO) { db.getShowById(ep.showId) }
            val g = settings.value
            player.playEpisode(
                episode = ep,
                speed = show?.speedOverride ?: g.defaultSpeed,
                skipIntroSec = show?.skipIntroSec ?: 0,
                skipOutroSec = show?.skipOutroSec ?: 0,
                autoPlay = false,
                volumeLeveling = g.volumeLeveling,
            )
            loadArtworkAndHalo(ep.artworkFor(g.artworkPreference))
            syncWidget(player.state.value)
        }
    }

    private fun maybeAutoDownloadIfEnabled(episodeId: Long) {
        if (!settings.value.autoDownloadSaved) return
        viewModelScope.launch(Dispatchers.IO) {
            if (!app.downloadManager.isOnUnmeteredWifi()) return@launch
            val ep = db.getEpisodeById(episodeId) ?: return@launch
            if (ep.isDownloaded) return@launch
            runCatching { repo.downloadEpisode(ep) }
                .onSuccess { reloadAll() }
        }
    }

    private fun healMissingArtworkOnStartup() {
        viewModelScope.launch(Dispatchers.IO) {
            val missing = db.getAllShows().filter { it.artworkUrl.isBlank() }
            if (missing.isNotEmpty()) {
                missing.forEach { s -> runCatching { repo.refreshShow(s.id) } }
                reloadAll()
            }
        }
    }

    private fun wirePlaybackCallbacks() {
        player.onProgressPersist = { epId, posSec, durSec ->
            viewModelScope.launch(Dispatchers.IO) {
                val ep = db.getEpisodeById(epId) ?: return@launch
                if (ep.state == EpisodeState.PLAYED && durSec > 0.0 && posSec >= durSec - 5.0) return@launch
                val nextState = if (ep.state == EpisodeState.NEW || ep.state == EpisodeState.ARCHIVED) {
                    EpisodeState.IN_PROGRESS
                } else null
                db.updateEpisodeProgress(epId, posSec, durSec, nextState)
                reloadAll()
            }
        }

        player.onEpisodeCompleted = { completed ->
            viewModelScope.launch {
                val wasExpanded = _playerExpanded.value
                if (settingsStore.lastEpisodeId == completed.id) {
                    settingsStore.lastEpisodeId = -1L
                }
                withContext(Dispatchers.IO) {
                    val dur = completed.durationSec.coerceAtLeast(completed.positionSec)
                    db.updateEpisodeProgress(completed.id, dur, dur, EpisodeState.PLAYED)
                    db.removeFromQueue(completed.id)
                    if (settings.value.autoDeletePlayed && completed.isDownloaded) {
                        repo.deleteDownload(completed)
                    }
                }
                reloadAll()
                syncMediaService(null)

                if (wasExpanded) {
                    _activeTab.value = AppTab.QUEUE
                    _playerExpanded.value = false
                    delay(260)
                }
                if (player.state.value.episode?.id == completed.id) {
                    player.clear()
                    syncWidget(player.state.value)
                }
            }
        }

        player.onPeriodicSync = { st -> syncMediaService(st) }

        PodcastMediaService.onPlayPause = { togglePlayPause() }
        PodcastMediaService.onSkipBack = { skipBack() }
        PodcastMediaService.onSkipForward = { skipForward() }
        PodcastMediaService.onSeekToMs = { ms -> seekTo(ms / 1000.0) }
    }

    fun reloadAll() {
        viewModelScope.launch(Dispatchers.IO) {
            val shows = db.getAllShows()
            val subIds = shows.map { it.id }.toSet()
            val inbox = db.getInboxEpisodes().filter { it.showId in subIds }
            val queue = db.getQueue()
            val recent = db.getRecentlyPlayed()
            val dlBytes = db.getTotalDownloadedBytes()
            val dlEps = db.getDownloadedEpisodesBySize()
            val selShow = _selectedShow.value?.let { db.getShowById(it.id) }
            val selEps = selShow?.let { db.getEpisodesForShow(it.id) }.orEmpty()

            _shows.value = shows
            _inboxEpisodes.value = inbox
            _queue.value = queue
            _queuedEpisodeIds.value = queue.map { it.episode.id }.toSet()
            _queuedGuids.value = queue.map { it.episode.guid }.toSet()
            _recentlyPlayed.value = recent
            _downloadedBytes.value = dlBytes
            _downloadedEpisodes.value = dlEps
            if (selShow != null) {
                _selectedShow.value = selShow
                _selectedShowEpisodes.value = selEps
            }
        }
    }

    fun selectTab(tab: AppTab) {
        if (_activeTab.value == tab) {
            when (tab) {
                AppTab.SUBS -> {
                    if (_selectedShow.value != null) {
                        _selectedShow.value = null
                    } else {
                        _tabReselectTick.value++
                    }
                }
                AppTab.DISCOVER -> {
                    if (_discoverPreview.value != null) {
                        closeDiscoverPreview()
                    } else if (_searchQuery.value.isNotBlank()) {
                        updateSearchQuery("")
                    } else {
                        _tabReselectTick.value++
                    }
                }
                AppTab.INBOX, AppTab.QUEUE -> {
                    _tabReselectTick.value++
                }
            }
            return
        }
        _activeTab.value = tab
        if (tab != AppTab.SUBS) {
            _selectedShow.value = null
        }
        if (tab != AppTab.DISCOVER) {
            closeDiscoverPreview()
        }
    }

    fun openShow(show: PodcastShow) {
        _selectedShow.value = show
        viewModelScope.launch(Dispatchers.IO) {
            _selectedShowEpisodes.value = db.getEpisodesForShow(show.id)
        }
    }

    /** Jump directly from Now Playing to the show's page (Subs if followed, Discover preview otherwise). */
    fun openShowById(showId: Long) {
        viewModelScope.launch {
            val show = withContext(Dispatchers.IO) { db.getShowById(showId) } ?: return@launch
            if (show.feedUrl == LocalAudioImporter.LOCAL_FEED_URL) return@launch
            val isSub = withContext(Dispatchers.IO) {
                db.isShowSubscribed(show.feedUrl, show.title, show.author)
            }
            _playerExpanded.value = false
            if (isSub) {
                _activeTab.value = AppTab.SUBS
                openShow(show)
            } else if (show.feedUrl.startsWith("http", ignoreCase = true)) {
                _activeTab.value = AppTab.DISCOVER
                openDiscoverPreview(
                    DirectoryPodcast(
                        title = show.title,
                        author = show.author,
                        feedUrl = show.feedUrl,
                        artworkUrl = show.artworkUrl,
                    )
                )
            }
        }
    }

    /** Sideload a local audio file straight into Saved without polluting Subs or Inbox. */
    fun importLocalAudio(uri: Uri) {
        viewModelScope.launch {
            showToast("Importing audio…")
            runCatching {
                withContext(Dispatchers.IO) {
                    val imported = LocalAudioImporter.importFromUri(app, uri)
                    db.insertLocalAudioEpisode(imported)
                }
            }.onSuccess { ep ->
                reloadAll()
                _activeTab.value = AppTab.QUEUE
                showToast("Added \"${ep.title}\" to Saved")
            }.onFailure { err ->
                AppLog.e("LocalAudio", "Import failed", err)
                showToast("Could not import audio: ${err.message ?: "unsupported file"}")
            }
        }
    }

    fun closeShow() {
        _selectedShow.value = null
    }

    fun expandPlayer() {
        if (playback.value.active) _playerExpanded.value = true
    }

    fun collapsePlayer() {
        _playerExpanded.value = false
    }

    fun setSettingsOpen(open: Boolean) {
        _settingsOpen.value = open
    }

    fun showToast(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        toastJob?.cancel()
        _toast.value = ToastMessage(message, actionLabel, onAction)
        toastJob = viewModelScope.launch {
            val ms = when {
                actionLabel != null -> 3400L
                message.length > 42 -> 3800L
                else -> 2400L
            }
            delay(ms)
            _toast.value = null
        }
    }

    fun dismissToast() {
        toastJob?.cancel()
        _toast.value = null
    }

    // ---- Discovery & Feeds ----

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _searching.value = false
            _searchResults.value = emptyList()
            return
        }
        searchJob = viewModelScope.launch {
            delay(350)
            executeSearch(trimmed, showErrorToast = false)
        }
    }

    fun performSearch() {
        searchJob?.cancel()
        val q = _searchQuery.value.trim()
        if (q.isBlank()) {
            _searching.value = false
            _searchResults.value = emptyList()
            return
        }
        if (!FeedLinkResolver.looksLikePodcastLink(q)) {
            settingsStore.addRecentSearch(q)
        }
        searchJob = viewModelScope.launch {
            executeSearch(q, showErrorToast = true)
        }
    }

    fun recordSearchHistory(query: String) {
        if (!FeedLinkResolver.looksLikePodcastLink(query)) {
            settingsStore.addRecentSearch(query)
        }
    }

    fun removeRecentSearch(query: String) {
        settingsStore.removeRecentSearch(query)
    }

    private suspend fun executeSearch(query: String, showErrorToast: Boolean) {
        _searching.value = true
        val isLink = FeedLinkResolver.looksLikePodcastLink(query)
        runCatching {
            if (isLink) {
                listOf(repo.resolveLinkToDirectoryItem(query))
            } else {
                val suggestion = LocalSpellChecker.suggestCorrection(app, query)
                repo.directory.searchItunes(query, spellSuggestion = suggestion)
            }
        }
            .onSuccess { results ->
                if (_searchQuery.value.trim() == query) {
                    _searchResults.value = results
                }
            }
            .onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                if (_searchQuery.value.trim() == query) {
                    if (isLink) {
                        _searchResults.value = emptyList()
                        showToast(err.message ?: "Could not resolve podcast link")
                    } else if (showErrorToast) {
                        showToast("Search failed: ${err.message ?: "offline"}")
                    }
                }
            }
        if (_searchQuery.value.trim() == query) {
            _searching.value = false
        }
    }

    fun openDiscoverPreview(item: DirectoryPodcast) {
        previewJob?.cancel()
        _discoverPreview.value = DiscoverPreviewState(item = item, loading = true)
        previewJob = viewModelScope.launch {
            runCatching { repo.previewFeed(item.feedUrl) }
                .onSuccess { parsed ->
                    _discoverPreview.value = DiscoverPreviewState(
                        item = item.copy(artworkUrl = item.artworkUrl.ifBlank { parsed.show.artworkUrl }),
                        loading = false,
                        parsed = parsed,
                    )
                }
                .onFailure { err ->
                    _discoverPreview.value = DiscoverPreviewState(
                        item = item,
                        loading = false,
                        error = err.message ?: "Could not load feed info",
                    )
                }
        }
    }

    fun closeDiscoverPreview() {
        previewJob?.cancel()
        _discoverPreview.value = null
    }

    fun queueDiscoverEpisode(show: PodcastShow, episode: Episode) {
        viewModelScope.launch {
            val saved = repo.queueDiscoverEpisode(show, episode)
            reloadAll()
            maybeAutoDownloadIfEnabled(saved.id)
            showToast("Saved", actionLabel = "Undo") {
                viewModelScope.launch(Dispatchers.IO) {
                    db.removeFromQueue(saved.id)
                    reloadAll()
                }
            }
        }
    }

    fun playDiscoverEpisode(show: PodcastShow, episode: Episode) {
        viewModelScope.launch {
            val saved = repo.saveDiscoverEpisodeForPlay(show, episode)
            playEpisode(saved, expand = true)
        }
    }

    fun subscribe(
        feedUrl: String,
        fallbackArtworkUrl: String = "",
        authUsername: String = "",
        authPassword: String = "",
    ) {
        val clean = feedUrl.trim()
        if (clean.isBlank() || clean in _subscribingUrls.value) return
        viewModelScope.launch {
            _subscribingUrls.value = _subscribingUrls.value + clean
            val existingIds = _shows.value.map { it.id }.toSet()
            runCatching {
                repo.subscribe(
                    feedUrl = clean,
                    fallbackArtworkUrl = fallbackArtworkUrl,
                    authUsername = authUsername,
                    authPassword = authPassword,
                )
            }
                .onSuccess { show ->
                    val already = show.id in existingIds
                    reloadAll()
                    if (!already && settings.value.autoDownloadSaved) {
                        viewModelScope.launch { repo.autoDownloadSavedIfWifi(); reloadAll() }
                    }
                    showToast(
                        if (already) "Already following ${show.title}"
                        else "Followed ${show.title} · latest saved"
                    )
                }
                .onFailure { err ->
                    showToast("Could not follow: ${err.message ?: "invalid feed"}")
                }
            _subscribingUrls.value = _subscribingUrls.value - clean
        }
    }

    fun refreshAllFeeds() {
        if (_refreshing.value || refreshInFlight) return
        refreshInFlight = true
        viewModelScope.launch {
            _refreshing.value = true
            try {
                val result = runCatching { repo.refreshAllShowsDetailed() }.getOrNull()
                if (result != null && result.succeededShows > 0) {
                    settingsStore.lastAutoRefreshAtMs = System.currentTimeMillis()
                }
                val count = result?.totalNew ?: 0
                reloadAll()
                showToast(if (count > 0) "$count new episode${if (count == 1) "" else "s"}" else "All feeds up to date")
            } finally {
                _refreshing.value = false
                refreshInFlight = false
            }
        }
    }

    fun refreshFeedsIfStale(minIntervalMs: Long = 15 * 60_000L) {
        if (refreshInFlight || _refreshing.value) return
        val now = System.currentTimeMillis()
        if (now - settingsStore.lastAutoRefreshAtMs < minIntervalMs) return
        refreshInFlight = true
        viewModelScope.launch {
            try {
                val hasShows = withContext(Dispatchers.IO) { db.getAllShows().isNotEmpty() }
                if (!hasShows) return@launch
                val result = runCatching { repo.refreshAllShowsDetailed() }.getOrNull()
                if (result != null && result.succeededShows > 0) {
                    settingsStore.lastAutoRefreshAtMs = System.currentTimeMillis()
                    reloadAll()
                    if (result.totalNew > 0) {
                        val n = result.totalNew
                        showToast("$n new episode${if (n == 1) "" else "s"}")
                    }
                }
            } finally {
                refreshInFlight = false
            }
        }
    }

    fun unsubscribe(show: PodcastShow, deleteSaved: Boolean = false) {
        viewModelScope.launch {
            val activeEpId = playback.value.episode?.takeIf { it.showId == show.id }?.id
            repo.unsubscribe(show.id, deleteSaved = deleteSaved, preserveEpisodeId = activeEpId)
            _selectedShow.value = null
            reloadAll()
            showToast(
                if (deleteSaved) "Unfollowed ${show.title} & cleared saved"
                else "Unfollowed ${show.title}"
            )
        }
    }

    fun updateShowSettings(
        showId: Long,
        speedOverride: Float?,
        skipIntroSec: Int,
        skipOutroSec: Int,
        autoQueueMode: AutoQueueMode,
        notifyNew: Boolean,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            db.updateShowSettings(
                showId = showId,
                speedOverride = speedOverride,
                skipIntroSec = skipIntroSec,
                skipOutroSec = skipOutroSec,
                autoQueueMode = autoQueueMode,
                notifyNew = notifyNew,
            )
            reloadAll()
        }
        val activeEp = playback.value.episode
        if (activeEp?.showId == showId) {
            val g = settings.value
            player.setSpeed(speedOverride ?: g.defaultSpeed)
        }
        showToast("Show settings saved")
    }

    fun toggleShowMuted(show: PodcastShow) {
        val nextMuted = !show.isMuted
        viewModelScope.launch(Dispatchers.IO) {
            db.setShowMuted(show.id, nextMuted)
            reloadAll()
        }
        showToast(
            if (nextMuted) "Muted ${show.title} · hidden from Inbox"
            else "Unmuted ${show.title}"
        )
    }

    // ---- Inbox & Queue Triage (with Undo) ----

    /** Swipe right in Inbox: mark episode for Queue (keeps its New/In Progress dot in Queue). */
    fun swipeInboxToQueue(episode: Episode) {
        val wasQueued = episode.id in _queuedEpisodeIds.value
        viewModelScope.launch(Dispatchers.IO) {
            db.addToQueue(episode.id, toFront = false)
            reloadAll()
        }
        maybeAutoDownloadIfEnabled(episode.id)
        showToast("Saved", actionLabel = "Undo") {
            viewModelScope.launch(Dispatchers.IO) {
                if (!wasQueued) db.removeFromQueue(episode.id)
                reloadAll()
            }
        }
    }

    /** Swipe left in Inbox: remove episode from Inbox. */
    fun swipeInboxDismiss(episode: Episode) {
        val prevState = episode.state
        viewModelScope.launch(Dispatchers.IO) {
            db.updateEpisodeState(episode.id, EpisodeState.ARCHIVED)
            reloadAll()
        }
        showToast("Removed from Inbox", actionLabel = "Undo") {
            viewModelScope.launch(Dispatchers.IO) {
                db.updateEpisodeState(episode.id, prevState)
                reloadAll()
            }
        }
    }

    /** Bulk save selected episodes from Inbox into Saved (with single UNDO). */
    fun bulkSaveFromInbox(episodes: List<Episode>) {
        if (episodes.isEmpty()) return
        val ids = episodes.map { it.id }
        viewModelScope.launch(Dispatchers.IO) {
            ids.forEach { id -> db.addToQueue(id, toFront = false) }
            reloadAll()
            if (settings.value.autoDownloadSaved) {
                repo.autoDownloadSavedIfWifi()
                reloadAll()
            }
        }
        val n = ids.size
        showToast("Saved $n episode${if (n == 1) "" else "s"}", actionLabel = "Undo") {
            viewModelScope.launch(Dispatchers.IO) {
                ids.forEach { id -> db.removeFromQueue(id) }
                reloadAll()
            }
        }
    }

    /** Bulk remove selected episodes from Inbox (with single UNDO). */
    fun bulkDismissFromInbox(episodes: List<Episode>) {
        if (episodes.isEmpty()) return
        val prev = episodes.map { it.id to it.state }
        viewModelScope.launch(Dispatchers.IO) {
            prev.forEach { (id, _) -> db.updateEpisodeState(id, EpisodeState.ARCHIVED) }
            reloadAll()
        }
        val n = prev.size
        showToast("Removed $n from Inbox", actionLabel = "Undo") {
            viewModelScope.launch(Dispatchers.IO) {
                prev.forEach { (id, state) -> db.updateEpisodeState(id, state) }
                reloadAll()
            }
        }
    }

    /** Bulk mark selected episodes as listened / played (with single UNDO). */
    fun bulkMarkPlayed(episodes: List<Episode>) {
        if (episodes.isEmpty()) return
        val prev = episodes.map { it.id to it.state }
        viewModelScope.launch(Dispatchers.IO) {
            prev.forEach { (id, _) -> db.updateEpisodeState(id, EpisodeState.PLAYED) }
            reloadAll()
        }
        val n = prev.size
        showToast("Marked $n as listened", actionLabel = "Undo") {
            viewModelScope.launch(Dispatchers.IO) {
                prev.forEach { (id, state) -> db.updateEpisodeState(id, state) }
                reloadAll()
            }
        }
    }

    /** Swipe left in Queue: remove episode from Queue. */
    fun swipeQueueRemove(episode: Episode) {
        val prevState = episode.state
        viewModelScope.launch(Dispatchers.IO) {
            db.removeFromQueue(episode.id)
            if (episode.state == EpisodeState.NEW) {
                db.updateEpisodeState(episode.id, EpisodeState.ARCHIVED)
            }
            reloadAll()
        }
        showToast("Removed from Saved", actionLabel = "Undo") {
            viewModelScope.launch(Dispatchers.IO) {
                db.updateEpisodeState(episode.id, prevState)
                db.addToQueue(episode.id, toFront = false)
                reloadAll()
            }
        }
    }

    /** Bulk remove selected episodes from Saved (with single UNDO). */
    fun bulkRemoveFromSaved(episodes: List<Episode>) {
        if (episodes.isEmpty()) return
        val prev = episodes.map { it.id to it.state }
        viewModelScope.launch(Dispatchers.IO) {
            prev.forEach { (id, state) ->
                db.removeFromQueue(id)
                if (state == EpisodeState.NEW) {
                    db.updateEpisodeState(id, EpisodeState.ARCHIVED)
                }
            }
            reloadAll()
        }
        val n = prev.size
        showToast("Removed $n from Saved", actionLabel = "Undo") {
            viewModelScope.launch(Dispatchers.IO) {
                prev.forEach { (id, state) ->
                    db.updateEpisodeState(id, state)
                    db.addToQueue(id, toFront = false)
                }
                reloadAll()
            }
        }
    }

    /** Bulk download selected episodes that aren't already downloaded. */
    fun bulkDownloadEpisodes(episodes: List<Episode>) {
        val pending = episodes.filter { !it.isDownloaded && !it.audioUrl.startsWith("file://") }
        if (pending.isEmpty()) {
            showToast("Already downloaded")
            return
        }
        showToast("Downloading ${pending.size} episode${if (pending.size == 1) "" else "s"}")
        viewModelScope.launch {
            val (ok, failed, firstErr) = downloadBatch(pending)
            reportBatchDownloadResult(ok, failed, firstErr)
        }
    }

    /** Download all un-downloaded episodes currently in Saved. */
    fun downloadAllSaved() {
        if (_downloadingAllSaved.value) return
        val pending = _queue.value
            .map { it.episode }
            .filter { !it.isDownloaded && !it.audioUrl.startsWith("file://") }
        if (pending.isEmpty()) {
            showToast("All saved episodes downloaded")
            return
        }
        _downloadingAllSaved.value = true
        showToast("Downloading ${pending.size} episode${if (pending.size == 1) "" else "s"}")
        viewModelScope.launch {
            try {
                val (ok, failed, firstErr) = downloadBatch(pending)
                reportBatchDownloadResult(ok, failed, firstErr)
            } finally {
                _downloadingAllSaved.value = false
            }
        }
    }

    private suspend fun downloadBatch(pending: List<Episode>): Triple<Int, Int, String?> {
        val sem = Semaphore(2)
        var ok = 0
        var failed = 0
        var firstErr: String? = null
        coroutineScope {
            pending.map { ep ->
                async {
                    sem.withPermit {
                        if (app.downloadManager.isDownloading(ep.id)) return@withPermit
                        runCatching { repo.downloadEpisode(ep) }
                            .onSuccess { updated ->
                                ok++
                                player.updateEpisodeMetadata(updated)
                                reloadAll()
                            }
                            .onFailure { err ->
                                if (err !is java.util.concurrent.CancellationException) {
                                    failed++
                                    if (firstErr == null) firstErr = err.message
                                }
                            }
                    }
                }
            }.awaitAll()
        }
        return Triple(ok, failed, firstErr)
    }

    private fun reportBatchDownloadResult(ok: Int, failed: Int, firstErr: String?) {
        when {
            failed > 0 && ok > 0 -> showToast("Downloaded $ok · $failed failed")
            failed > 0 -> showToast("Download failed: ${firstErr ?: "network error"}")
            ok > 0 -> showToast("Downloaded $ok episode${if (ok == 1) "" else "s"}")
        }
    }

    // ---- Playback ----

    fun playEpisodeAt(episode: Episode, startSec: Double) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                db.updateEpisodeProgress(episode.id, startSec, episode.durationSec, EpisodeState.IN_PROGRESS)
            }
            playEpisode(episode.copy(positionSec = startSec), expand = true)
        }
    }

    fun playEpisode(episode: Episode, expand: Boolean = false) {
        viewModelScope.launch {
            val fresh = withContext(Dispatchers.IO) { db.getEpisodeById(episode.id) } ?: episode
            val show = withContext(Dispatchers.IO) { db.getShowById(fresh.showId) }
            val g = settings.value

            val effSpeed = show?.speedOverride ?: g.defaultSpeed
            val intro = show?.skipIntroSec ?: 0
            val outro = show?.skipOutroSec ?: 0

            settingsStore.lastEpisodeId = fresh.id

            withContext(Dispatchers.IO) {
                if (fresh.state == EpisodeState.NEW || fresh.state == EpisodeState.ARCHIVED) {
                    db.updateEpisodeState(fresh.id, EpisodeState.IN_PROGRESS)
                }
            }

            player.playEpisode(
                episode = fresh,
                speed = effSpeed,
                skipIntroSec = intro,
                skipOutroSec = outro,
                autoPlay = true,
                volumeLeveling = g.volumeLeveling,
            )
            if (expand) _playerExpanded.value = true
            reloadAll()
            loadArtworkAndHalo(fresh.artworkFor(g.artworkPreference))
            syncMediaService(player.state.value)
        }
    }

    fun togglePlayPause() {
        if (!playback.value.active) {
            val firstQueued = _queue.value.firstOrNull()?.episode
            if (firstQueued != null) {
                playEpisode(firstQueued, expand = false)
            }
            return
        }
        player.togglePlayPause(settings.value.smartRewind)
        syncMediaService(player.state.value)
    }

    fun skipBack() {
        player.skipBy(-settings.value.skipBackSec)
        syncMediaService(player.state.value)
    }

    fun skipForward() {
        player.skipBy(settings.value.skipForwardSec)
        syncMediaService(player.state.value)
    }

    fun seekTo(seconds: Double) {
        player.seekTo(seconds)
        syncMediaService(player.state.value)
    }

    fun cyclePlaybackSpeed() {
        val next = nextSpeedStep(playback.value.speed)
        player.setSpeed(next)
        syncMediaService(player.state.value)
    }

    fun setSleepMinutes(minutes: Int) {
        player.setSleepTimerMinutes(minutes)
        showToast(if (minutes > 0) "Sleep timer · ${minutes}m" else "Sleep timer off")
    }

    fun setSleepEndOfEpisode() {
        player.setSleepEndOfEpisode()
        showToast("Sleep at end of episode")
    }

    fun cancelSleepTimer() {
        player.cancelSleepTimer()
        showToast("Sleep timer off")
    }

    fun toggleQueueMembership(episode: Episode) {
        val inQueue = episode.id in _queuedEpisodeIds.value
        if (inQueue) {
            swipeQueueRemove(episode)
        } else {
            addToQueue(episode, toFront = false)
        }
    }

    private fun addToQueue(episode: Episode, toFront: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            db.addToQueue(episode.id, toFront = toFront)
            reloadAll()
        }
        maybeAutoDownloadIfEnabled(episode.id)
        showToast(if (toFront) "Playing next" else "Saved")
    }

    fun markPlayed(episode: Episode) {
        viewModelScope.launch(Dispatchers.IO) {
            db.updateEpisodeProgress(episode.id, episode.durationSec, episode.durationSec, EpisodeState.PLAYED)
            db.removeFromQueue(episode.id)
            if (settings.value.autoDeletePlayed && episode.isDownloaded) {
                repo.deleteDownload(episode)
            }
            reloadAll()
        }
        if (player.state.value.episode?.id == episode.id) {
            if (settingsStore.lastEpisodeId == episode.id) settingsStore.lastEpisodeId = -1L
            _playerExpanded.value = false
            player.clear()
            syncMediaService(null)
            syncWidget(player.state.value)
        }
        showToast("Marked listened")
    }

    fun markUnplayed(episode: Episode) {
        viewModelScope.launch(Dispatchers.IO) {
            db.updateEpisodeProgress(episode.id, 0.0, episode.durationSec, EpisodeState.NEW)
            reloadAll()
        }
        showToast("Marked new")
    }

    fun toggleDownload(episode: Episode) {
        if (app.downloadManager.isDownloading(episode.id)) {
            app.downloadManager.cancelDownload(episode.id)
            showToast("Download cancelled")
            return
        }
        viewModelScope.launch {
            if (episode.isDownloaded) {
                repo.deleteDownload(episode)
                reloadAll()
                showToast("Download removed")
            } else {
                showToast("Downloading…")
                runCatching { repo.downloadEpisode(episode) }
                    .onSuccess { updated ->
                        player.updateEpisodeMetadata(updated)
                        reloadAll()
                        showToast("Downloaded for offline playback")
                    }
                    .onFailure { err ->
                        if (err !is java.util.concurrent.CancellationException) {
                            showToast("Download failed: ${err.message ?: "error"}")
                        }
                    }
            }
        }
    }

    // ---- Settings & OPML ----

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val prev = settingsStore.settings.value
        settingsStore.update(transform)
        val next = settingsStore.settings.value
        if (next.backgroundRefresh != prev.backgroundRefresh) {
            FeedSyncJobService.syncSchedule(app, next.backgroundRefresh)
        }
        if (next.artworkPreference != prev.artworkPreference) {
            playback.value.episode?.let { ep ->
                loadArtworkAndHalo(ep.artworkFor(next.artworkPreference))
            }
        }
        if (next.defaultSpeed != prev.defaultSpeed) {
            val activeEp = playback.value.episode
            if (activeEp != null) {
                viewModelScope.launch {
                    val show = withContext(Dispatchers.IO) { db.getShowById(activeEp.showId) }
                    if (show?.speedOverride == null) {
                        player.setSpeed(next.defaultSpeed)
                        syncMediaService(player.state.value)
                    }
                }
            }
        }
        if (next.volumeLeveling != prev.volumeLeveling) {
            player.setVolumeLeveling(next.volumeLeveling)
        }
        if (next.autoDownloadSaved && !prev.autoDownloadSaved) {
            viewModelScope.launch {
                val dl = repo.autoDownloadSavedIfWifi()
                if (dl > 0) {
                    reloadAll()
                    showToast("Downloaded $dl saved episode${if (dl == 1) "" else "s"}")
                }
            }
        }
    }

    fun exportBackupJson(): String = repo.exportBackupJson(settingsStore)

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            showToast("Restoring backup…")
            runCatching { repo.importBackupJson(json, settingsStore) }
                .onSuccess { count ->
                    reloadAll()
                    showToast("Restored $count show${if (count == 1) "" else "s"}")
                }
                .onFailure { err ->
                    AppLog.e("Backup", "Restore failed", err)
                    showToast("Restore failed: ${err.message ?: "invalid file"}")
                }
        }
    }

    fun exportDebugLog(): String = AppLog.dump()

    fun clearAllDownloads() {
        viewModelScope.launch {
            val removed = repo.clearAllDownloads()
            reloadAll()
            showToast("Cleared $removed download${if (removed == 1) "" else "s"}")
        }
    }

    fun importOpml(xml: String) {
        viewModelScope.launch {
            showToast("Importing OPML…")
            val added = runCatching { repo.importOpml(xml) }.getOrDefault(0)
            reloadAll()
            showToast("Imported $added podcast${if (added == 1) "" else "s"}")
        }
    }

    fun exportOpmlXml(): String = repo.exportOpml()

    // ---- Artwork Spotlight & Foreground Service ----

    private fun loadArtworkAndHalo(url: String) {
        if (url.isBlank()) {
            lastArtUrl = ""
            cachedArtBitmap = null
            _coverBackground.value = null
            return
        }
        if (url == lastArtUrl && cachedArtBitmap != null) return
        lastArtUrl = url
        viewModelScope.launch(Dispatchers.IO) {
            val req = ImageRequest.Builder(app)
                .data(url)
                .allowHardware(false)
                .size(256)
                .build()
            val res = app.imageLoader.execute(req)
            val bmp = (res as? SuccessResult)?.drawable?.let { (it as? BitmapDrawable)?.bitmap }
            cachedArtBitmap = bmp
            _coverBackground.value = CoverSpotlight.extractCoverBackground(bmp)
            syncMediaService(player.state.value)
        }
    }

    private fun syncWidget(pb: PlaybackState?) {
        val ep = pb?.episode
        if (pb == null || ep == null) {
            KoanotoWidgetProvider.updateAll(app, "Ready to listen", "Koanoto", false)
            return
        }
        val rem = if (pb.durationSec > 1.0) " · -${formatClock((pb.durationSec - pb.positionSec).coerceAtLeast(0.0))}" else ""
        KoanotoWidgetProvider.updateAll(app, ep.title, "${ep.showTitle}$rem", pb.playing)
    }

    private fun syncMediaService(pb: PlaybackState?) {
        syncWidget(pb)
        val ep = pb?.episode
        if (pb == null || ep == null) {
            PodcastMediaService.sync(app, false, false, "", "", 0L, 0L, 1f, null)
            return
        }
        PodcastMediaService.sync(
            context = app,
            active = true,
            playing = pb.playing,
            title = ep.title,
            showTitle = ep.showTitle,
            positionMs = (pb.positionSec * 1000.0).toLong(),
            durationMs = (pb.durationSec * 1000.0).toLong(),
            speed = pb.speed,
            artwork = cachedArtBitmap,
        )
    }

    override fun onCleared() {
        player.persistProgress()
        super.onCleared()
    }
}
