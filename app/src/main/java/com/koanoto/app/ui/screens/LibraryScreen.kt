package com.koanoto.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.koanoto.app.model.*
import com.koanoto.app.theme.PodColors
import com.koanoto.app.theme.PodType
import com.koanoto.app.ui.PodcastViewModel
import com.koanoto.app.ui.components.BrandMark
import com.koanoto.app.ui.components.EpisodeActionSheet
import com.koanoto.app.ui.components.EpisodeNotesSheet
import com.koanoto.app.ui.components.EpisodeRow
import com.koanoto.app.ui.components.EpisodeStatusIndicator
import com.koanoto.app.ui.components.TactileSwipeRow

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(vm: PodcastViewModel) {
    val shows by vm.shows.collectAsState()
    val queue by vm.queue.collectAsState()
    val settings by vm.settings.collectAsState()
    val selectedShow by vm.selectedShow.collectAsState()
    val showEpisodes by vm.selectedShowEpisodes.collectAsState()
    val queuedIds by vm.queuedEpisodeIds.collectAsState()
    val playback by vm.playback.collectAsState()
    val dlProgress by vm.downloadProgress.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val haptic = LocalHapticFeedback.current
    var longPressedShow by remember { mutableStateOf<PodcastShow?>(null) }
    var unfollowFromGrid by remember { mutableStateOf<PodcastShow?>(null) }
    val gridListState = rememberLazyListState()
    val reselectTick by vm.tabReselectTick.collectAsState()

    LaunchedEffect(reselectTick) {
        if (reselectTick > 0 && selectedShow == null) {
            longPressedShow = null
            if (gridListState.firstVisibleItemIndex > 0 || gridListState.firstVisibleItemScrollOffset > 0) {
                gridListState.animateScrollToItem(0)
            }
        }
    }

    val sortedShows = remember(shows, settings.subsSortOrder) {
        when (settings.subsSortOrder) {
            SubsSortOrder.LAST_ADDED -> shows.sortedByDescending { it.id }
            SubsSortOrder.ALPHABETICAL -> shows.sortedBy { it.title.lowercase() }
            SubsSortOrder.RECENT_ACTIVITY -> shows.sortedWith(
                compareByDescending<PodcastShow> { it.latestEpisodeAt }.thenByDescending { it.id }
            )
        }
    }

    val show = selectedShow
    if (show != null) {
        BackHandler { vm.closeShow() }
        ShowDetailScreen(
            show = show,
            episodes = showEpisodes,
            queuedIds = queuedIds,
            playbackEpisodeId = playback.episode?.id,
            downloadProgress = dlProgress,
            artworkPreference = settings.artworkPreference,
            onBack = { vm.closeShow() },
            onPlay = { vm.playEpisode(it, expand = true) },
            onPlayAt = { ep, sec -> vm.playEpisodeAt(ep, sec) },
            onToggleQueue = { vm.toggleQueueMembership(it) },
            onQueueFront = { vm.addToQueue(it, toFront = true) },
            onQueueEnd = { vm.addToQueue(it, toFront = false) },
            onToggleDownload = { vm.toggleDownload(it) },
            onTogglePlayed = { ep ->
                if (ep.state == EpisodeState.PLAYED) vm.markUnplayed(ep) else vm.markPlayed(ep)
            },
            onArchive = { vm.archiveEpisode(it) },
            onSaveSettings = { sp, intro, outro, autoQ, notifyNew ->
                vm.updateShowSettings(show.id, sp, intro, outro, autoQ, notifyNew)
            },
            onToggleMuted = { vm.toggleShowMuted(show) },
            onUnsubscribe = { deleteSaved -> vm.unsubscribe(show, deleteSaved = deleteSaved) },
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Subs", style = PodType.pageTitle)
            if (shows.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            vm.updateSettings { it.copy(subsSortOrder = it.subsSortOrder.next()) }
                        }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapVert,
                        contentDescription = "Sort order",
                        tint = PodColors.Gold,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = settings.subsSortOrder.label,
                        style = PodType.label.copy(color = PodColors.GoldBright, fontSize = 14.sp),
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { vm.refreshAllFeeds() },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            if (shows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("No subscriptions yet", style = PodType.heroTitle.copy(fontSize = 20.sp))
                        Text("Followed shows appear here in a clean covers-only grid.", style = PodType.cardSub)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(PodColors.GoldWash)
                                .border(1.dp, PodColors.BorderGold, RoundedCornerShape(999.dp))
                                .clickable { vm.selectTab(AppTab.DISCOVER) }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Text("Explore podcasts", style = PodType.cardTitle.copy(color = PodColors.GoldBright, fontSize = 13.sp))
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = gridListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 20.dp),
                ) {
                // 3-column covers-only grid
                val rows = sortedShows.chunked(3)
                items(rows) { rowShows ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        rowShows.forEach { s ->
                            val shape = RoundedCornerShape(16.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(shape)
                                    .background(PodColors.SurfaceElev)
                                    .border(0.75.dp, PodColors.Border, shape)
                                    .combinedClickable(
                                        onClick = { vm.openShow(s) },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            longPressedShow = s
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (s.artworkUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = s.artworkUrl,
                                        contentDescription = s.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(
                                        s.title,
                                        style = PodType.cardSub,
                                        maxLines = 2,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                                if (s.isMuted) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(7.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.72f))
                                            .border(0.75.dp, PodColors.Border, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                                            contentDescription = "Muted",
                                            tint = PodColors.Muted,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                } else if (s.unplayedCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(PodColors.GoldBright)
                                            .border(1.5.dp, PodColors.Black, CircleShape),
                                    )
                                }
                            }
                        }
                        repeat(3 - rowShows.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        }
    }

    longPressedShow?.let { target ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { longPressedShow = null },
            sheetState = sheetState,
            containerColor = PodColors.Surface,
            scrimColor = PodColors.Scrim,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(target.title, style = PodType.cardTitle.copy(fontSize = 18.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (target.author.isNotBlank()) {
                    Text(target.author, style = PodType.cardSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                HorizontalDivider(
                    color = PodColors.Border,
                    thickness = 0.75.dp,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            longPressedShow = null
                            vm.toggleShowMuted(target)
                        }
                        .padding(horizontal = 8.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        imageVector = if (target.isMuted) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = null,
                        tint = PodColors.GoldBright,
                        modifier = Modifier.size(23.dp),
                    )
                    Column {
                        Text(
                            text = if (target.isMuted) "Unmute in Inbox" else "Mute in Inbox",
                            style = PodType.cardTitle,
                        )
                        Text(
                            text = if (target.isMuted) "Show new episodes in Inbox again" else "Keep in Subs, hide new episodes from Inbox",
                            style = PodType.cardSub,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            longPressedShow = null
                            unfollowFromGrid = target
                        }
                        .padding(horizontal = 8.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RemoveCircleOutline,
                        contentDescription = null,
                        tint = PodColors.Danger,
                        modifier = Modifier.size(23.dp),
                    )
                    Text("Unfollow", style = PodType.cardTitle.copy(color = PodColors.Danger))
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    unfollowFromGrid?.let { target ->
        val savedCount = remember(queue, target.id) { queue.count { it.episode.showId == target.id } }
        var deleteSaved by remember(target.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { unfollowFromGrid = null },
            containerColor = PodColors.SurfaceElev,
            title = { Text("Unfollow ${target.title}?", style = PodType.cardTitle.copy(fontSize = 20.sp)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Removes this podcast and its Inbox items. Anything currently playing will continue.",
                        style = PodType.cardSub,
                    )
                    if (savedCount > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(PodColors.Surface)
                                .border(
                                    1.dp,
                                    if (deleteSaved) PodColors.Danger.copy(alpha = 0.5f) else PodColors.Border,
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable { deleteSaved = !deleteSaved }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Checkbox(
                                checked = deleteSaved,
                                onCheckedChange = { deleteSaved = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = PodColors.Danger,
                                    uncheckedColor = PodColors.Muted,
                                    checkmarkColor = PodColors.Ivory,
                                ),
                            )
                            Text(
                                text = "Also delete $savedCount saved episode${if (savedCount == 1) "" else "s"}",
                                style = PodType.cardSub.copy(color = PodColors.Ivory),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        unfollowFromGrid = null
                        vm.unsubscribe(target, deleteSaved = deleteSaved)
                    },
                ) {
                    Text(
                        text = if (deleteSaved) "Unfollow & delete" else "Unfollow",
                        style = PodType.label.copy(color = PodColors.Danger),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { unfollowFromGrid = null }) {
                    Text("Cancel", style = PodType.label.copy(color = PodColors.Muted))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShowDetailScreen(
    show: PodcastShow,
    episodes: List<Episode>,
    queuedIds: Set<Long>,
    playbackEpisodeId: Long?,
    downloadProgress: Map<Long, Float>,
    artworkPreference: ArtworkPreference,
    onBack: () -> Unit,
    onPlay: (Episode) -> Unit,
    onPlayAt: (Episode, Double) -> Unit,
    onToggleQueue: (Episode) -> Unit,
    onQueueFront: (Episode) -> Unit,
    onQueueEnd: (Episode) -> Unit,
    onToggleDownload: (Episode) -> Unit,
    onTogglePlayed: (Episode) -> Unit,
    onArchive: (Episode) -> Unit,
    onSaveSettings: (Float?, Int, Int, AutoQueueMode, Boolean) -> Unit,
    onToggleMuted: () -> Unit,
    onUnsubscribe: (deleteSaved: Boolean) -> Unit,
) {
    var actionEpisode by remember { mutableStateOf<Episode?>(null) }
    var notesEpisode by remember { mutableStateOf<Episode?>(null) }
    var showSettingsOpen by remember { mutableStateOf(false) }
    var confirmUnfollowOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var unplayedOnly by remember { mutableStateOf(false) }
    val savedCount = remember(episodes, queuedIds) { episodes.count { it.id in queuedIds } }
    val filteredEpisodes = remember(episodes, searchQuery, unplayedOnly) {
        val q = searchQuery.trim()
        val base = episodes.filter { ep ->
            (!unplayedOnly || ep.state != EpisodeState.PLAYED) &&
                (q.isBlank() || FuzzySearch.matchesEpisode(q, ep.title, ep.summary))
        }
        if (q.isBlank()) base
        else base.sortedByDescending { ep -> FuzzySearch.scoreMatch(q, ep.title, ep.summary) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = PodColors.Ivory)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showSettingsOpen = true }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = PodColors.Gold, modifier = Modifier.size(19.dp))
                    Text("Audio", style = PodType.label.copy(color = PodColors.GoldBright, fontSize = 14.sp))
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(PodColors.SurfaceElev)
                            .border(0.75.dp, PodColors.Border, RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (show.artworkUrl.isNotBlank()) {
                            AsyncImage(
                                model = show.artworkUrl,
                                contentDescription = show.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            BrandMark(size = 34.dp)
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(show.title, style = PodType.heroTitle.copy(fontSize = 20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (show.author.isNotBlank()) {
                            Text(show.author, style = PodType.cardSub.copy(color = PodColors.Gold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val epCountLabel = if (show.isMuted) "${episodes.size} episodes · Muted" else "${episodes.size} episodes"
                            Text(
                                text = epCountLabel,
                                style = PodType.cardSub.copy(fontSize = 13.sp),
                                modifier = if (show.isMuted) Modifier.clickable { onToggleMuted() } else Modifier,
                            )
                            Text(
                                text = "Unfollow",
                                style = PodType.label.copy(color = PodColors.Danger, fontSize = 14.sp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { confirmUnfollowOpen = true }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                if (show.description.isNotBlank()) {
                    Text(
                        text = RichNoteParser.stripMarkdownLinks(show.description),
                        style = PodType.bodyLight.copy(fontSize = 14.sp, color = PodColors.Muted),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                if (episodes.size > 3) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search episodes…", style = PodType.cardSub.copy(fontSize = 14.sp)) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = PodColors.Muted, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = if (searchQuery.isNotBlank()) {
                                {
                                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = PodColors.Muted, modifier = Modifier.size(16.dp))
                                    }
                                }
                            } else null,
                            singleLine = true,
                            textStyle = PodType.cardSub.copy(color = PodColors.Ivory, fontSize = 14.sp),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PodColors.Gold,
                                unfocusedBorderColor = PodColors.Border,
                                focusedContainerColor = PodColors.Surface,
                                unfocusedContainerColor = PodColors.Surface,
                                cursorColor = PodColors.GoldBright,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (unplayedOnly) PodColors.GoldWash else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable { unplayedOnly = !unplayedOnly }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = if (unplayedOnly) "Unplayed" else "All",
                                style = if (unplayedOnly) PodType.label.copy(color = PodColors.GoldBright, fontSize = 14.sp) else PodType.cardSub.copy(fontSize = 14.sp),
                            )
                        }
                    }
                }
                HorizontalDivider(color = PodColors.Border, thickness = 0.75.dp, modifier = Modifier.padding(top = 4.dp))
            }

            if (filteredEpisodes.isEmpty()) {
                item {
                    Text(
                        text = "No matching episodes.",
                        style = PodType.cardSub,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                    )
                }
            } else {
                items(filteredEpisodes, key = { it.id }) { ep ->
                    val isQueued = ep.id in queuedIds
                    TactileSwipeRow(
                        enableSwipeRight = false,
                        enableSwipeLeft = true,
                        dismissOnLeft = false,
                        leftLabel = if (isQueued) "Saved" else "Save",
                        onSwipeLeft = { if (!isQueued) onToggleQueue(ep) },
                    ) {
                        EpisodeRow(
                            episode = ep,
                            isPlayingNow = playbackEpisodeId == ep.id,
                            isQueued = isQueued,
                            downloadFraction = downloadProgress[ep.id],
                            showDownloadButton = true,
                            artworkPreference = artworkPreference,
                            onPlay = { onPlay(ep) },
                            onOpenNotes = { notesEpisode = ep },
                            onQuickQueue = { onToggleQueue(ep) },
                            onToggleDownload = { onToggleDownload(ep) },
                            onMore = { actionEpisode = ep },
                        )
                    }
                }
            }
        }
    }

    actionEpisode?.let { ep ->
        EpisodeActionSheet(
            episode = ep,
            isQueued = ep.id in queuedIds,
            onDismiss = { actionEpisode = null },
            onShowNotes = { notesEpisode = ep },
            onPlayNext = { onQueueFront(ep) },
            onAddEnd = { onQueueEnd(ep) },
            onToggleDownload = { onToggleDownload(ep) },
            onTogglePlayed = { onTogglePlayed(ep) },
            onArchive = { onArchive(ep) },
        )
    }

    notesEpisode?.let { ep ->
        val latestEp = episodes.firstOrNull { it.id == ep.id } ?: ep
        EpisodeNotesSheet(
            episode = latestEp,
            onDismiss = { notesEpisode = null },
            onPlay = { onPlay(latestEp) },
            isQueued = latestEp.id in queuedIds,
            onToggleQueue = { onToggleQueue(latestEp) },
            onToggleDownload = { onToggleDownload(latestEp) },
            onJumpToSec = { sec -> onPlayAt(latestEp, sec) },
        )
    }

    if (confirmUnfollowOpen) {
        var deleteSaved by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { confirmUnfollowOpen = false },
            containerColor = PodColors.SurfaceElev,
            title = { Text("Unfollow ${show.title}?", style = PodType.cardTitle.copy(fontSize = 20.sp)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (savedCount > 0) {
                            "Removes this podcast and its Inbox items. Anything currently playing will continue."
                        } else {
                            "Removes this podcast and its Inbox items from Koanoto. Anything currently playing will continue."
                        },
                        style = PodType.cardSub,
                    )
                    if (savedCount > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(PodColors.Surface)
                                .border(1.dp, if (deleteSaved) PodColors.Danger.copy(alpha = 0.5f) else PodColors.Border, RoundedCornerShape(12.dp))
                                .clickable { deleteSaved = !deleteSaved }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Checkbox(
                                checked = deleteSaved,
                                onCheckedChange = { deleteSaved = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = PodColors.Danger,
                                    uncheckedColor = PodColors.Muted,
                                    checkmarkColor = PodColors.Ivory,
                                ),
                            )
                            Text(
                                text = "Also delete $savedCount saved episode${if (savedCount == 1) "" else "s"}",
                                style = PodType.cardSub.copy(color = PodColors.Ivory),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmUnfollowOpen = false
                        onUnsubscribe(deleteSaved)
                    },
                ) {
                    Text(
                        text = if (deleteSaved) "Unfollow & delete" else "Unfollow",
                        style = PodType.cardTitle.copy(color = PodColors.Danger, fontSize = 13.sp),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmUnfollowOpen = false }) {
                    Text("Cancel", style = PodType.cardSub)
                }
            },
        )
    }

    if (showSettingsOpen) {
        var speed by remember(show) { mutableStateOf(show.speedOverride) }
        var intro by remember(show) { mutableIntStateOf(show.skipIntroSec) }
        var outro by remember(show) { mutableIntStateOf(show.skipOutroSec) }
        var autoQ by remember(show) { mutableStateOf(show.autoQueueMode) }
        var notifyNew by remember(show) { mutableStateOf(show.notifyNew) }

        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSettingsOpen = false },
            sheetState = sheetState,
            containerColor = PodColors.Surface,
            scrimColor = PodColors.Scrim,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Per-show overrides", style = PodType.kicker)
                Text(show.title, style = PodType.cardTitle.copy(fontSize = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Playback speed", style = PodType.cardTitle)
                    SmallGoldPill(speed?.let { formatSpeed(it) } ?: "Global") {
                        speed = when (speed) {
                            null -> 1.0f
                            1.0f -> 1.25f
                            1.25f -> 1.5f
                            else -> null
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Auto-skip intro", style = PodType.cardTitle)
                    SmallGoldPill(if (intro == 0) "Off" else "${intro}s") {
                        intro = when (intro) { 0 -> 15; 15 -> 30; 30 -> 45; 45 -> 60; else -> 0 }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Auto-skip outro", style = PodType.cardTitle)
                    SmallGoldPill(if (outro == 0) "Off" else "${outro}s") {
                        outro = when (outro) { 0 -> 30; 30 -> 60; 60 -> 90; else -> 0 }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("New episodes", style = PodType.cardTitle)
                    SmallGoldPill(autoQ.label) {
                        val all = AutoQueueMode.entries
                        autoQ = all[(all.indexOf(autoQ) + 1) % all.size]
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Notify on new episode", style = PodType.cardTitle)
                        Text("Quiet alert during background sync", style = PodType.cardSub.copy(fontSize = 12.sp))
                    }
                    Switch(
                        checked = notifyNew,
                        onCheckedChange = { notifyNew = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PodColors.OnGold,
                            checkedTrackColor = PodColors.Gold,
                            uncheckedThumbColor = PodColors.Muted,
                            uncheckedTrackColor = PodColors.SurfaceElev,
                        ),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PodColors.DangerWash)
                            .border(1.dp, PodColors.Danger.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                            .clickable {
                                showSettingsOpen = false
                                confirmUnfollowOpen = true
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text("Unfollow", style = PodType.cardTitle.copy(color = PodColors.Danger, fontSize = 13.sp))
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PodColors.Gold)
                            .clickable {
                                onSaveSettings(speed, intro, outro, autoQ, notifyNew)
                                showSettingsOpen = false
                            }
                            .padding(horizontal = 22.dp, vertical = 10.dp),
                    ) {
                        Text("Save", style = PodType.cardTitle.copy(color = PodColors.OnGold, fontSize = 13.sp))
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun SmallGoldPill(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(PodColors.GoldWash)
            .border(1.dp, PodColors.BorderGold, RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text, style = PodType.cardTitle.copy(color = PodColors.GoldBright, fontSize = 13.sp))
    }
}
