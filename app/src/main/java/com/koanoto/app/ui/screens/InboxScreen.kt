package com.koanoto.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.koanoto.app.model.*
import com.koanoto.app.theme.PodColors
import com.koanoto.app.theme.PodType
import com.koanoto.app.ui.PodcastViewModel
import com.koanoto.app.ui.components.BrandMark
import com.koanoto.app.ui.components.EpisodeActionSheet
import com.koanoto.app.ui.components.EpisodeNotesSheet
import com.koanoto.app.ui.components.EpisodeRow
import com.koanoto.app.ui.components.TactileSwipeRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(vm: PodcastViewModel) {
    val episodes by vm.inboxEpisodes.collectAsState()
    val settings by vm.settings.collectAsState()
    val queuedIds by vm.queuedEpisodeIds.collectAsState()
    val shows by vm.shows.collectAsState()
    val playback by vm.playback.collectAsState()
    val dlProgress by vm.downloadProgress.collectAsState()
    val refreshing by vm.refreshing.collectAsState()

    var actionEpisode by remember { mutableStateOf<Episode?>(null) }
    var notesEpisode by remember { mutableStateOf<Episode?>(null) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val selectionMode = selectedIds.isNotEmpty()
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val reselectTick by vm.tabReselectTick.collectAsState()

    LaunchedEffect(reselectTick) {
        if (reselectTick > 0) {
            selectedIds = emptySet()
            actionEpisode = null
            notesEpisode = null
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.animateScrollToItem(0)
            }
        }
    }

    // Prune any selected IDs that are no longer in Inbox
    LaunchedEffect(episodes) {
        if (selectedIds.isNotEmpty()) {
            val valid = episodes.map { it.id }.toSet()
            selectedIds = selectedIds.intersect(valid)
        }
    }

    if (selectionMode) {
        BackHandler { selectedIds = emptySet() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Editorial top bar — transforms into bulk action bar during multi-select
        if (selectionMode) {
            val allSelected = episodes.isNotEmpty() && selectedIds.size == episodes.size
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PodColors.Surface)
                            .border(1.dp, PodColors.Border, RoundedCornerShape(999.dp))
                            .clickable {
                                selectedIds = if (allSelected) emptySet() else episodes.map { it.id }.toSet()
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = if (allSelected) "Deselect all" else "Select all",
                            style = PodType.label.copy(fontSize = 13.sp, color = PodColors.IvorySoft),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(PodColors.GoldWash)
                            .border(1.dp, PodColors.BorderGold, RoundedCornerShape(999.dp))
                            .clickable {
                                val chosen = episodes.filter { it.id in selectedIds }
                                selectedIds = emptySet()
                                vm.bulkSaveFromInbox(chosen)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save selected", tint = PodColors.GoldBright, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save", style = PodType.cardTitle.copy(color = PodColors.GoldBright, fontSize = 13.sp))
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(PodColors.Surface)
                            .border(1.dp, PodColors.Border, RoundedCornerShape(999.dp))
                            .clickable {
                                val chosen = episodes.filter { it.id in selectedIds }
                                selectedIds = emptySet()
                                vm.bulkMarkPlayed(chosen)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.CheckCircleOutline, contentDescription = "Mark listened", tint = PodColors.IvorySoft, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Listened", style = PodType.cardTitle.copy(color = PodColors.Ivory, fontSize = 13.sp))
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(PodColors.DangerWash)
                            .border(1.dp, PodColors.Danger.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                            .clickable {
                                val chosen = episodes.filter { it.id in selectedIds }
                                selectedIds = emptySet()
                                vm.bulkDismissFromInbox(chosen)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete selected", tint = PodColors.Danger, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete", style = PodType.cardTitle.copy(color = PodColors.Danger, fontSize = 13.sp))
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BrandMark(size = 24.dp)
                    Text("Inbox", style = PodType.pageTitle)
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(PodColors.Surface)
                        .border(1.dp, PodColors.Border, CircleShape)
                        .clickable { vm.setSettingsOpen(true) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = PodColors.IvorySoft, modifier = Modifier.size(21.dp))
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { vm.refreshAllFeeds() },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            if (episodes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BrandMark(size = 44.dp, color = PodColors.Gold.copy(alpha = 0.65f))
                        Text(
                            text = if (shows.isEmpty()) "No podcasts followed yet" else "Inbox is clear",
                            style = PodType.heroTitle.copy(fontSize = 20.sp),
                        )
                        Text(
                            text = if (shows.isEmpty()) {
                                "Follow shows in Discover or import an OPML file—their latest episodes will arrive here."
                            } else {
                                "Pull down to check your subscriptions for new releases."
                            },
                            style = PodType.cardSub,
                        )
                        if (shows.isEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(PodColors.GoldWash)
                                    .border(1.dp, PodColors.BorderGold, RoundedCornerShape(999.dp))
                                    .clickable { vm.selectTab(AppTab.DISCOVER) }
                                    .padding(horizontal = 20.dp, vertical = 11.dp),
                            ) {
                                Text("Discover shows", style = PodType.cardTitle.copy(color = PodColors.GoldBright, fontSize = 13.sp))
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(episodes, key = { it.id }) { ep ->
                        val isSelected = ep.id in selectedIds
                        TactileSwipeRow(
                            modifier = Modifier.animateItem(),
                            enableSwipeRight = !selectionMode,
                            enableSwipeLeft = !selectionMode,
                            dismissOnRight = true,
                            dismissOnLeft = true,
                            rightLabel = "Remove",
                            leftLabel = "Save",
                            onSwipeRight = { vm.swipeInboxDismiss(ep) },
                            onSwipeLeft = { vm.swipeInboxToQueue(ep) },
                        ) {
                            EpisodeRow(
                                episode = ep,
                                isPlayingNow = playback.episode?.id == ep.id,
                                isQueued = ep.id in queuedIds,
                                downloadFraction = dlProgress[ep.id],
                                showDownloadButton = false,
                                artworkPreference = settings.artworkPreference,
                                selectionMode = selectionMode,
                                isSelected = isSelected,
                                onPlay = { vm.playEpisode(ep, expand = true) },
                                onOpenNotes = {
                                    if (selectionMode) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedIds = if (isSelected) selectedIds - ep.id else selectedIds + ep.id
                                    } else {
                                        notesEpisode = ep
                                    }
                                },
                                onLongPress = {
                                    selectedIds = if (isSelected) selectedIds - ep.id else selectedIds + ep.id
                                },
                                onQuickQueue = { vm.swipeInboxToQueue(ep) },
                                onMore = { actionEpisode = ep },
                            )
                        }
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
            onPlayNext = { vm.addToQueue(ep, toFront = true) },
            onAddEnd = { vm.swipeInboxToQueue(ep) },
            onToggleDownload = { vm.toggleDownload(ep) },
            onTogglePlayed = {
                if (ep.state == EpisodeState.PLAYED) vm.markUnplayed(ep) else vm.markPlayed(ep)
            },
            onArchive = { vm.swipeInboxDismiss(ep) },
        )
    }

    notesEpisode?.let { ep ->
        val latestEp = episodes.firstOrNull { it.id == ep.id } ?: ep
        EpisodeNotesSheet(
            episode = latestEp,
            onDismiss = { notesEpisode = null },
            onPlay = { vm.playEpisode(latestEp, expand = true) },
            isQueued = latestEp.id in queuedIds,
            onToggleQueue = { vm.toggleQueueMembership(latestEp) },
            onToggleDownload = { vm.toggleDownload(latestEp) },
            onJumpToSec = { sec -> vm.playEpisodeAt(latestEp, sec) },
        )
    }
}
