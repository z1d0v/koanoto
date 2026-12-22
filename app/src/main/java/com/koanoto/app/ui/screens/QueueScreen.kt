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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.koanoto.app.model.Episode
import com.koanoto.app.model.EpisodeState
import com.koanoto.app.theme.PodColors
import com.koanoto.app.theme.PodType
import com.koanoto.app.ui.PodcastViewModel
import com.koanoto.app.ui.components.ArtworkThumbnail
import com.koanoto.app.ui.components.DownloadedBadgeOverlay
import com.koanoto.app.ui.components.EpisodeNotesSheet
import com.koanoto.app.ui.components.EpisodeProgressBar
import com.koanoto.app.ui.components.EpisodeStatusIndicator
import com.koanoto.app.ui.components.HarmonicEqBars
import com.koanoto.app.ui.components.SelectionCheckOverlay
import com.koanoto.app.ui.components.SortOrderButton
import com.koanoto.app.ui.components.TabHeader
import com.koanoto.app.ui.components.TactileSwipeRow

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(vm: PodcastViewModel) {
    val queue by vm.queue.collectAsState()
    val recentlyPlayed by vm.recentlyPlayed.collectAsState()
    val playback by vm.playback.collectAsState()
    val settings by vm.settings.collectAsState()
    val dlProgress by vm.downloadProgress.collectAsState()
    val downloadingAllSaved by vm.downloadingAllSaved.collectAsState()
    val haptic = LocalHapticFeedback.current

    var pullPulse by remember { mutableStateOf(false) }
    LaunchedEffect(pullPulse) {
        if (pullPulse) {
            delay(450)
            pullPulse = false
        }
    }

    val sortedQueue = remember(queue, settings.savedSortOrder) {
        settings.savedSortOrder.sort(queue)
    }
    val hasPendingDownloads = remember(queue) {
        queue.any { !it.episode.isDownloaded && !it.episode.audioUrl.startsWith("file://") }
    }

    var notesEpisode by remember { mutableStateOf<Episode?>(null) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val selectionMode = selectedIds.isNotEmpty()

    LaunchedEffect(queue) {
        if (selectedIds.isNotEmpty()) {
            val valid = queue.map { it.episode.id }.toSet()
            selectedIds = selectedIds.intersect(valid)
        }
    }

    if (selectionMode) {
        BackHandler { selectedIds = emptySet() }
    }

    val listState = rememberLazyListState()
    val reselectTick by vm.tabReselectTick.collectAsState()
    LaunchedEffect(reselectTick) {
        if (reselectTick > 0) {
            selectedIds = emptySet()
            notesEpisode = null
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.animateScrollToItem(0)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (selectionMode) {
            val allSelected = queue.isNotEmpty() && selectedIds.size == queue.size
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(PodColors.Surface)
                            .border(1.dp, PodColors.Border, CircleShape)
                            .clickable { selectedIds = emptySet() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel selection", tint = PodColors.IvorySoft, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = "${selectedIds.size} selected",
                        style = PodType.kicker,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PodColors.Surface)
                            .border(1.dp, PodColors.Border, RoundedCornerShape(999.dp))
                            .clickable {
                                selectedIds = if (allSelected) emptySet() else queue.map { it.episode.id }.toSet()
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = if (allSelected) "None" else "All",
                            style = PodType.label.copy(fontSize = 13.sp, color = PodColors.IvorySoft),
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PodColors.GoldWash)
                            .border(1.dp, PodColors.BorderGold, RoundedCornerShape(999.dp))
                            .clickable {
                                val chosen = queue.map { it.episode }.filter { it.id in selectedIds }
                                selectedIds = emptySet()
                                vm.bulkDownloadEpisodes(chosen)
                            }
                            .padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Download selected", tint = PodColors.GoldBright, modifier = Modifier.size(17.dp))
                        Text("Download", style = PodType.cardTitle.copy(color = PodColors.GoldBright, fontSize = 13.sp))
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PodColors.DangerWash)
                            .border(1.dp, PodColors.Danger.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                            .clickable {
                                val chosen = queue.map { it.episode }.filter { it.id in selectedIds }
                                selectedIds = emptySet()
                                vm.bulkRemoveFromSaved(chosen)
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove selected", tint = PodColors.Danger, modifier = Modifier.size(18.dp))
                        Text("Remove", style = PodType.cardTitle.copy(color = PodColors.Danger, fontSize = 13.sp))
                    }
                }
            }
        } else {
            TabHeader("Saved") {
                if (queue.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        SortOrderButton(
                            label = settings.savedSortOrder.label,
                            onClick = { vm.updateSettings { it.copy(savedSortOrder = it.savedSortOrder.next()) } },
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !downloadingAllSaved) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    vm.downloadAllSaved()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                downloadingAllSaved -> CircularProgressIndicator(
                                    color = PodColors.GoldBright,
                                    trackColor = PodColors.Track,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                hasPendingDownloads -> Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Download all saved",
                                    tint = PodColors.GoldBright,
                                    modifier = Modifier.size(21.dp),
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.DownloadDone,
                                    contentDescription = "All saved episodes downloaded",
                                    tint = PodColors.Green,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (queue.isEmpty() && recentlyPlayed.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Nothing saved yet", style = PodType.heroTitle.copy(fontSize = 20.sp))
                    Text(
                        "Swipe left on any episode in Inbox, Subs, or Discover to save it here for listening.",
                        style = PodType.cardSub,
                    )
                }
            }
        } else {
            val pullState = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = pullPulse,
                onRefresh = {
                    pullPulse = true
                    vm.downloadAllSaved()
                },
                state = pullState,
                indicator = {
                    val frac = pullState.distanceFraction.coerceIn(0f, 1.35f)
                    if (frac > 0.02f || pullPulse) {
                        val ready = frac >= 1f || pullPulse
                        val offsetY = if (pullPulse) 14.dp else (-34).dp + (48.dp * frac.coerceAtMost(1.1f))
                        val alpha = if (pullPulse) 1f else (frac * 2.4f).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .offset(y = offsetY)
                                .alpha(alpha)
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(PodColors.SurfaceElev)
                                .border(
                                    width = 1.dp,
                                    color = when {
                                        ready && hasPendingDownloads -> PodColors.GoldBright
                                        ready -> PodColors.Green
                                        else -> PodColors.Border
                                    },
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                pullPulse || downloadingAllSaved -> CircularProgressIndicator(
                                    color = PodColors.GoldBright,
                                    trackColor = PodColors.Track,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                !hasPendingDownloads -> Icon(
                                    imageVector = Icons.Rounded.DownloadDone,
                                    contentDescription = "All downloaded",
                                    tint = PodColors.Green,
                                    modifier = Modifier.size(20.dp),
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Pull to download all",
                                    tint = if (ready) PodColors.GoldBright else PodColors.Muted,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .scale(0.84f + 0.16f * frac.coerceAtMost(1f)),
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                if (queue.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Nothing saved yet", style = PodType.cardTitle.copy(fontSize = 16.sp))
                            Text(
                                "Swipe left on any episode in Inbox, Subs, or Discover to save it here.",
                                style = PodType.cardSub,
                            )
                        }
                    }
                } else {
                    items(sortedQueue, key = { it.queueId }) { entry ->
                        val ep = entry.episode
                        val isCurrent = playback.episode?.id == ep.id
                        val isCurrentPlaying = isCurrent && playback.playing
                        val isSelected = ep.id in selectedIds
                        val dlFrac = dlProgress[ep.id]
                        val isLocalFile = ep.audioUrl.startsWith("file://")

                        TactileSwipeRow(
                            modifier = Modifier.animateItem(),
                            enableSwipeRight = !selectionMode,
                            enableSwipeLeft = !selectionMode && !isLocalFile,
                            dismissOnRight = true,
                            dismissOnLeft = false,
                            rightLabel = "Remove",
                            rightIcon = Icons.Rounded.DeleteOutline,
                            rightColor = PodColors.Danger,
                            leftLabel = if (ep.isDownloaded) "Remove download" else "Download",
                            leftIcon = if (ep.isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.ArrowDownward,
                            leftColor = if (ep.isDownloaded) PodColors.Green else PodColors.GoldBright,
                            onSwipeRight = { vm.swipeQueueRemove(ep) },
                            onSwipeLeft = { vm.toggleDownload(ep) },
                        ) {
                            val progressFrac = if (isCurrent && playback.durationSec > 1.0) {
                                (playback.positionSec / playback.durationSec).toFloat().coerceIn(0f, 1f)
                            } else {
                                ep.progressFrac
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSelected || isCurrent) PodColors.GoldWash else PodColors.Black)
                                    .combinedClickable(
                                        onClick = {
                                            if (selectionMode) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedIds = if (isSelected) selectedIds - ep.id else selectedIds + ep.id
                                            } else {
                                                notesEpisode = ep
                                            }
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            selectedIds = if (isSelected) selectedIds - ep.id else selectedIds + ep.id
                                        },
                                    )
                                    .padding(horizontal = 20.dp, vertical = 13.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    ArtworkThumbnail(
                                        url = ep.artworkFor(settings.artworkPreference),
                                        contentDescription = ep.title,
                                        size = 62.dp,
                                        cornerRadius = 14.dp,
                                        fallbackMarkSize = 26.dp,
                                        borderColor = if (isSelected || isCurrent) PodColors.GoldBright else PodColors.Border,
                                        borderWidth = if (isSelected || isCurrent) 1.5.dp else 0.75.dp,
                                    ) {
                                        if (selectionMode) {
                                            SelectionCheckOverlay(selected = isSelected)
                                        } else {
                                            DownloadedBadgeOverlay(
                                                isDownloaded = ep.isDownloaded,
                                                downloadFraction = dlFrac,
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = ep.title,
                                            style = PodType.cardTitle.copy(
                                                fontSize = 15.sp,
                                                lineHeight = 20.sp,
                                                color = if (isCurrent) PodColors.GoldBright else PodColors.Ivory,
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (ep.showTitle.isNotBlank()) {
                                            Text(
                                                text = ep.showTitle,
                                                style = PodType.cardSub,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            if (isCurrent) {
                                                HarmonicEqBars(playing = playback.playing, height = 10.dp)
                                            } else {
                                                EpisodeStatusIndicator(state = ep.state)
                                            }
                                            val meta = ep.formatMetaLine()
                                            if (meta.isNotBlank()) {
                                                Text(
                                                    text = meta,
                                                    style = PodType.cardSub.copy(
                                                        fontSize = 13.sp,
                                                        color = if (isCurrent) PodColors.Gold else PodColors.Muted,
                                                    ),
                                                    maxLines = 1,
                                                )
                                            }
                                            if (dlFrac != null) {
                                                Text(
                                                    text = "${(dlFrac * 100).toInt()}%",
                                                    style = PodType.monoGold,
                                                )
                                            }
                                        }
                                    }

                                    if (!selectionMode) {
                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (isCurrent) vm.togglePlayPause() else vm.playEpisode(ep, expand = true)
                                            },
                                            modifier = Modifier.size(46.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (isCurrentPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = if (isCurrentPlaying) "Pause" else "Play",
                                                tint = PodColors.GoldBright,
                                                modifier = Modifier.size(29.dp),
                                            )
                                        }
                                    }
                                }

                                if (progressFrac > 0.01f && ep.state != EpisodeState.PLAYED) {
                                    EpisodeProgressBar(fraction = progressFrac)
                                }
                            }
                        }
                    }
                }

                if (recentlyPlayed.isNotEmpty()) {
                    item {
                        Text(
                            text = "Recently played",
                            style = PodType.kicker,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        )
                    }
                    items(recentlyPlayed, key = { "recent-${it.id}" }) { ep ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { notesEpisode = ep }
                                .padding(horizontal = 20.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ArtworkThumbnail(
                                url = ep.artworkFor(settings.artworkPreference),
                                contentDescription = ep.title,
                                size = 52.dp,
                                cornerRadius = 11.dp,
                                fallbackMarkSize = 18.dp,
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    EpisodeStatusIndicator(state = ep.state)
                                    Text(
                                        ep.title,
                                        style = PodType.cardTitle.copy(fontSize = 15.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    ep.showTitle,
                                    style = PodType.cardSub,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.5.dp)
                                        .clip(CircleShape)
                                        .background(PodColors.Track),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ep.progressFrac.coerceIn(0.03f, 1f))
                                            .fillMaxHeight()
                                            .background(PodColors.Gold),
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    vm.playEpisode(ep, expand = true)
                                },
                                modifier = Modifier.size(42.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play",
                                    tint = PodColors.Gold,
                                    modifier = Modifier.size(25.dp),
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    notesEpisode?.let { ep ->
        val latestEp = queue.firstOrNull { it.episode.id == ep.id }?.episode ?: ep
        val inQueue = queue.any { it.episode.id == latestEp.id }
        EpisodeNotesSheet(
            episode = latestEp,
            onDismiss = { notesEpisode = null },
            onPlay = { vm.playEpisode(latestEp, expand = true) },
            isQueued = inQueue,
            onToggleQueue = {
                vm.toggleQueueMembership(latestEp)
                if (inQueue) notesEpisode = null
            },
            onToggleDownload = { vm.toggleDownload(latestEp) },
            onJumpToSec = { sec -> vm.playEpisodeAt(latestEp, sec) },
        )
    }
}
