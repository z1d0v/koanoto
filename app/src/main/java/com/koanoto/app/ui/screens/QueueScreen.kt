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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.koanoto.app.model.Episode
import com.koanoto.app.model.QueueEntry
import com.koanoto.app.model.SavedSortOrder
import com.koanoto.app.model.formatDurationShort
import com.koanoto.app.model.formatSpeed
import com.koanoto.app.theme.PodColors
import com.koanoto.app.theme.PodType
import com.koanoto.app.ui.PodcastViewModel
import com.koanoto.app.ui.components.BrandMark
import com.koanoto.app.ui.components.EpisodeNotesSheet
import com.koanoto.app.ui.components.EpisodeStatusIndicator
import com.koanoto.app.ui.components.HarmonicEqBars
import com.koanoto.app.ui.components.TactileSwipeRow

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QueueScreen(vm: PodcastViewModel) {
    val queue by vm.queue.collectAsState()
    val recentlyPlayed by vm.recentlyPlayed.collectAsState()
    val playback by vm.playback.collectAsState()
    val settings by vm.settings.collectAsState()
    val dlProgress by vm.downloadProgress.collectAsState()
    val haptic = LocalHapticFeedback.current

    val sortedQueue = remember(queue, settings.savedSortOrder) {
        when (settings.savedSortOrder) {
            SavedSortOrder.LAST_SAVED -> queue.sortedByDescending { it.queueId }
            SavedSortOrder.PUBLISHED -> queue.sortedWith(
                compareByDescending<QueueEntry> { it.episode.publishedAt }.thenByDescending { it.queueId }
            )
        }
    }

    val effectiveSpeed = if (playback.active) playback.speed else settings.defaultSpeed
    val rawRemainingSec = queue.sumOf { it.episode.remainingSec }
    val adjustedRemainingSec = if (effectiveSpeed > 0.1f) rawRemainingSec / effectiveSpeed else rawRemainingSec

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Saved", style = PodType.pageTitle)
                    if (queue.isNotEmpty()) {
                        val dur = formatDurationShort(adjustedRemainingSec).ifBlank { "0m" }
                        Text(
                            text = "${queue.size} saved · $dur at ${formatSpeed(effectiveSpeed)}",
                            style = PodType.cardSub.copy(color = PodColors.Gold, fontSize = 13.sp),
                        )
                    }
                }
                if (queue.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.updateSettings { it.copy(savedSortOrder = it.savedSortOrder.next()) }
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
                            text = settings.savedSortOrder.label,
                            style = PodType.label.copy(color = PodColors.GoldBright, fontSize = 14.sp),
                        )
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
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PodColors.Black),
                            ) {
                                Row(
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
                                        .padding(horizontal = 20.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    val artUrl = ep.artworkFor(settings.artworkPreference)
                                    Box(
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(PodColors.SurfaceElev)
                                            .border(
                                                if (isSelected || isCurrent) 1.4.dp else 0.75.dp,
                                                if (isSelected || isCurrent) PodColors.GoldBright else PodColors.Border,
                                                RoundedCornerShape(12.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (artUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = artUrl,
                                                contentDescription = ep.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            BrandMark(size = 24.dp)
                                        }
                                        if (selectionMode) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = if (isSelected) 0.48f else 0.24f)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isSelected) PodColors.Gold else Color.Black.copy(alpha = 0.45f))
                                                        .border(
                                                            1.5.dp,
                                                            if (isSelected) PodColors.GoldBright else Color.White.copy(alpha = 0.8f),
                                                            CircleShape,
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = "Selected",
                                                            tint = PodColors.OnGold,
                                                            modifier = Modifier.size(14.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            if (isCurrent) {
                                                HarmonicEqBars(playing = playback.playing, height = 10.dp)
                                            } else {
                                                EpisodeStatusIndicator(state = ep.state)
                                            }
                                            Text(
                                                text = ep.title,
                                                style = PodType.cardTitle.copy(
                                                    fontSize = 15.sp,
                                                    color = if (isCurrent) PodColors.GoldBright else PodColors.Ivory,
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            val sub = listOf(ep.showTitle, formatDurationShort(ep.remainingSec))
                                                .filter { it.isNotBlank() }
                                                .joinToString(" · ")
                                            Text(
                                                text = sub,
                                                style = PodType.cardSub,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (dlFrac != null) {
                                                Text(
                                                    text = "${(dlFrac * 100).toInt()}%",
                                                    style = PodType.monoGold,
                                                )
                                            } else if (ep.isDownloaded) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DownloadDone,
                                                    contentDescription = "Downloaded",
                                                    tint = PodColors.Green,
                                                    modifier = Modifier.size(13.dp),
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
                                HorizontalDivider(
                                    color = PodColors.Border,
                                    thickness = 0.6.dp,
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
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
                            val recentArt = ep.artworkFor(settings.artworkPreference)
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(PodColors.SurfaceElev),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (recentArt.isNotBlank()) {
                                    AsyncImage(
                                        model = recentArt,
                                        contentDescription = ep.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    BrandMark(size = 18.dp)
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    EpisodeStatusIndicator(state = ep.state)
                                    Text(
                                        ep.title,
                                        style = PodType.cardTitle.copy(fontSize = 14.sp),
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
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play",
                                    tint = PodColors.Gold,
                                    modifier = Modifier.size(20.dp),
                                )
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
