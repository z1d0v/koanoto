package com.koanoto.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.koanoto.app.model.*
import com.koanoto.app.theme.PodColors
import com.koanoto.app.theme.PodType
import com.koanoto.app.ui.DiscoverPreviewState
import com.koanoto.app.ui.PodcastViewModel
import com.koanoto.app.ui.components.BrandMark
import com.koanoto.app.ui.components.EpisodeNotesSheet
import com.koanoto.app.ui.components.TactileSwipeRow

@Composable
fun DiscoverScreen(
    vm: PodcastViewModel,
    onRequestImportOpml: () -> Unit,
) {
    val query by vm.searchQuery.collectAsState()
    val results by vm.searchResults.collectAsState()
    val searching by vm.searching.collectAsState()
    val shows by vm.shows.collectAsState()
    val settings by vm.settings.collectAsState()
    val queuedGuids by vm.queuedGuids.collectAsState()
    val subscribingUrls by vm.subscribingUrls.collectAsState()
    val preview by vm.discoverPreview.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current

    fun isDirectoryItemSubscribed(item: DirectoryPodcast, parsedShow: PodcastShow? = null): Boolean {
        return shows.any { sub ->
            FeedIdentity.sameShow(sub.feedUrl, sub.title, sub.author, item.feedUrl, item.title, item.author) ||
                (parsedShow != null && FeedIdentity.sameShow(
                    sub.feedUrl,
                    sub.title,
                    sub.author,
                    parsedShow.feedUrl,
                    parsedShow.title,
                    parsedShow.author,
                ))
        }
    }
    var rssDialogOpen by remember { mutableStateOf(false) }

    // Full-screen Discover Show Detail (mirrors Subs -> Show Detail, with swipe-right to Queue)
    val activePreview = preview
    if (activePreview != null) {
        BackHandler { vm.closeDiscoverPreview() }
        DiscoverShowDetailScreen(
            state = activePreview,
            isSubscribed = isDirectoryItemSubscribed(activePreview.item, activePreview.parsed?.show),
            isWorking = activePreview.item.feedUrl.trim() in subscribingUrls,
            queuedGuids = queuedGuids,
            artworkPreference = settings.artworkPreference,
            onBack = { vm.closeDiscoverPreview() },
            onFollow = { vm.subscribe(activePreview.item.feedUrl, activePreview.item.artworkUrl) },
            onQueueEpisode = { show, ep -> vm.queueDiscoverEpisode(show, ep) },
            onPlayEpisode = { show, ep -> vm.playDiscoverEpisode(show, ep) },
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Discover", style = PodType.pageTitle)

            OutlinedTextField(
                value = query,
                onValueChange = { vm.updateSearchQuery(it) },
                placeholder = { Text("Search podcasts or topics…", style = PodType.cardSub) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = PodColors.Gold) },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(onClick = { vm.updateSearchQuery("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = PodColors.Muted)
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        vm.performSearch()
                        keyboard?.hide()
                    }
                ),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PodColors.Gold,
                    unfocusedBorderColor = PodColors.Border,
                    focusedContainerColor = PodColors.Surface,
                    unfocusedContainerColor = PodColors.Surface,
                    focusedTextColor = PodColors.Ivory,
                    unfocusedTextColor = PodColors.Ivory,
                    cursorColor = PodColors.GoldBright,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickDiscoverPill(Icons.Rounded.RssFeed, "Add RSS URL") { rssDialogOpen = true }
                QuickDiscoverPill(Icons.Rounded.UploadFile, "Import OPML") { onRequestImportOpml() }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (query.isBlank()) "Curated starters" else "Search results",
                style = PodType.kicker,
            )
            if (searching) {
                CircularProgressIndicator(
                    color = PodColors.Gold,
                    strokeWidth = 1.8.dp,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            items(results, key = { it.feedUrl }) { item ->
                val isSubscribed = isDirectoryItemSubscribed(item)
                val isWorking = item.feedUrl.trim() in subscribingUrls

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            keyboard?.hide()
                            vm.openDiscoverPreview(item)
                        }
                        .padding(horizontal = 20.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PodColors.SurfaceElev)
                            .border(0.75.dp, PodColors.Border, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item.artworkUrl.isNotBlank()) {
                            AsyncImage(
                                model = item.artworkUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            BrandMark(size = 24.dp)
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.title, style = PodType.cardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (item.author.isNotBlank()) {
                            Text(item.author, style = PodType.cardSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (item.genre.isNotBlank()) {
                            Text(item.genre, style = PodType.cardSub.copy(fontSize = 12.sp))
                        }
                    }

                    FollowButtonPill(
                        isSubscribed = isSubscribed,
                        isWorking = isWorking,
                        onFollow = { vm.subscribe(item.feedUrl, item.artworkUrl) },
                    )
                }
                HorizontalDivider(
                    color = PodColors.Border,
                    thickness = 0.6.dp,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
    }

    if (rssDialogOpen) {
        var rssText by remember { mutableStateOf("") }
        var showPrivateAuth by remember { mutableStateOf(false) }
        var authUser by remember { mutableStateOf("") }
        var authPass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rssDialogOpen = false },
            containerColor = PodColors.SurfaceElev,
            title = { Text("Add RSS Feed", style = PodType.cardTitle.copy(fontSize = 20.sp)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = rssText,
                        onValueChange = { rssText = it },
                        placeholder = { Text("https://example.com/feed.xml", style = PodType.cardSub) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PodColors.Gold,
                            unfocusedBorderColor = PodColors.Border,
                            focusedTextColor = PodColors.Ivory,
                            unfocusedTextColor = PodColors.Ivory,
                        ),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPrivateAuth = !showPrivateAuth }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (showPrivateAuth) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = PodColors.Gold,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (showPrivateAuth) "Hide private feed login" else "Private feed login (optional)",
                            style = PodType.monoGold.copy(fontSize = 12.sp),
                        )
                    }
                    if (showPrivateAuth) {
                        OutlinedTextField(
                            value = authUser,
                            onValueChange = { authUser = it },
                            placeholder = { Text("Username", style = PodType.cardSub) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PodColors.Gold,
                                unfocusedBorderColor = PodColors.Border,
                                focusedTextColor = PodColors.Ivory,
                                unfocusedTextColor = PodColors.Ivory,
                            ),
                        )
                        OutlinedTextField(
                            value = authPass,
                            onValueChange = { authPass = it },
                            placeholder = { Text("Password", style = PodType.cardSub) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PodColors.Gold,
                                unfocusedBorderColor = PodColors.Border,
                                focusedTextColor = PodColors.Ivory,
                                unfocusedTextColor = PodColors.Ivory,
                            ),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (rssText.isNotBlank()) {
                            vm.subscribe(
                                feedUrl = rssText.trim(),
                                authUsername = authUser.trim(),
                                authPassword = authPass,
                            )
                        }
                        rssDialogOpen = false
                    },
                ) {
                    Text("Follow", style = PodType.label.copy(color = PodColors.GoldBright))
                }
            },
            dismissButton = {
                TextButton(onClick = { rssDialogOpen = false }) {
                    Text("Cancel", style = PodType.label.copy(color = PodColors.Muted))
                }
            },
        )
    }
}

@Composable
private fun DiscoverShowDetailScreen(
    state: DiscoverPreviewState,
    isSubscribed: Boolean,
    isWorking: Boolean,
    queuedGuids: Set<String>,
    artworkPreference: ArtworkPreference,
    onBack: () -> Unit,
    onFollow: () -> Unit,
    onQueueEpisode: (PodcastShow, Episode) -> Unit,
    onPlayEpisode: (PodcastShow, Episode) -> Unit,
) {
    val item = state.item
    val artwork = item.artworkUrl.ifBlank { state.parsed?.show?.artworkUrl.orEmpty() }
    val resolvedShow = remember(state.parsed, item, artwork) {
        (state.parsed?.show ?: PodcastShow(
            feedUrl = item.feedUrl,
            title = item.title,
            author = item.author,
            artworkUrl = artwork,
        )).let { s -> if (s.artworkUrl.isBlank()) s.copy(artworkUrl = artwork) else s }
    }
    val episodes = remember(state.parsed, artwork) {
        state.parsed?.episodes
            ?.sortedByDescending { it.publishedAt }
            ?.map { ep ->
                if (ep.showArtworkUrl.isBlank() && artwork.isNotBlank()) ep.copy(showArtworkUrl = artwork) else ep
            }
            .orEmpty()
    }
    var descExpanded by remember { mutableStateOf(false) }
    var notesEpisode by remember { mutableStateOf<Episode?>(null) }
    val haptic = LocalHapticFeedback.current

    Column(modifier = Modifier.fillMaxSize()) {
        // Top navigation bar matching Subs -> Show Detail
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
            FollowButtonPill(
                isSubscribed = isSubscribed,
                isWorking = isWorking,
                onFollow = onFollow,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            // Show Hero Header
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
                        if (artwork.isNotBlank()) {
                            AsyncImage(
                                model = artwork,
                                contentDescription = resolvedShow.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            BrandMark(size = 34.dp)
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(resolvedShow.title, style = PodType.heroTitle.copy(fontSize = 20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (resolvedShow.author.isNotBlank()) {
                            Text(resolvedShow.author, style = PodType.cardSub.copy(color = PodColors.Gold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val meta = buildList {
                            if (item.genre.isNotBlank()) add(item.genre)
                            val count = if (episodes.isNotEmpty()) episodes.size else item.episodeCount
                            if (count > 0) add("$count episodes")
                        }.joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(meta, style = PodType.cardSub.copy(fontSize = 12.sp))
                        }
                    }
                }

                if (resolvedShow.description.isNotBlank()) {
                    Text(
                        text = resolvedShow.description,
                        style = PodType.bodyLight.copy(fontSize = 14.sp, color = PodColors.Muted),
                        maxLines = if (descExpanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { descExpanded = !descExpanded }
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }

                HorizontalDivider(color = PodColors.Border, thickness = 0.75.dp, modifier = Modifier.padding(top = 8.dp))

                if (!state.loading && episodes.isNotEmpty()) {
                    Text(
                        text = "Episodes",
                        style = PodType.kicker,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
            }

            when {
                state.loading -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                color = PodColors.Gold,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text("Loading episodes…", style = PodType.cardSub)
                        }
                    }
                }
                state.error != null -> {
                    item {
                        Text(
                            text = state.error,
                            style = PodType.cardSub.copy(color = PodColors.Danger),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                        )
                    }
                }
                else -> {
                    items(episodes, key = { it.guid }) { ep ->
                        val isQueued = ep.guid in queuedGuids
                        TactileSwipeRow(
                            enableSwipeRight = false,
                            enableSwipeLeft = true,
                            dismissOnLeft = false,
                            leftLabel = if (isQueued) "Saved" else "Save",
                            leftIcon = if (isQueued) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkAdd,
                            onSwipeLeft = { onQueueEpisode(resolvedShow, ep) },
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PodColors.Black)
                                    .clickable { notesEpisode = ep }
                                    .padding(horizontal = 20.dp, vertical = 13.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    val epArt = ep.artworkFor(artworkPreference)
                                    Box(
                                        modifier = Modifier
                                            .size(62.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(PodColors.SurfaceElev)
                                            .border(0.75.dp, PodColors.Border, RoundedCornerShape(14.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onPlayEpisode(resolvedShow, ep)
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (epArt.isNotBlank()) {
                                            AsyncImage(
                                                model = epArt,
                                                contentDescription = "Play ${ep.title}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            BrandMark(size = 26.dp)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(3.dp)
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.68f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = androidx.compose.ui.graphics.Color.White,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = ep.title,
                                            style = PodType.cardTitle,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val epMeta = listOf(
                                            formatDurationShort(ep.durationSec),
                                            formatRelativeDate(ep.publishedAt),
                                        ).filter { it.isNotBlank() }.joinToString(" · ")
                                        if (epMeta.isNotBlank()) {
                                            Text(epMeta, style = PodType.mono.copy(fontSize = 12.sp))
                                        }
                                        if (ep.summary.isNotBlank()) {
                                            Text(
                                                text = RichNoteParser.stripMarkdownLinks(ep.summary),
                                                style = PodType.cardSub.copy(fontSize = 14.sp),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onQueueEpisode(resolvedShow, ep)
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isQueued) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                            contentDescription = if (isQueued) "Saved" else "Save",
                                            tint = if (isQueued) PodColors.GoldBright else PodColors.Gold,
                                            modifier = Modifier.size(21.dp),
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
        }
    }

    notesEpisode?.let { ep ->
        EpisodeNotesSheet(
            episode = ep.copy(showTitle = resolvedShow.title),
            onDismiss = { notesEpisode = null },
            onPlay = { onPlayEpisode(resolvedShow, ep) },
            isQueued = ep.guid in queuedGuids,
            onToggleQueue = { onQueueEpisode(resolvedShow, ep) },
        )
    }
}

@Composable
private fun FollowButtonPill(
    isSubscribed: Boolean,
    isWorking: Boolean,
    onFollow: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (isSubscribed) PodColors.GreenWash else PodColors.GoldWash)
            .border(
                1.dp,
                if (isSubscribed) PodColors.Green.copy(alpha = 0.5f) else PodColors.BorderGold,
                RoundedCornerShape(999.dp),
            )
            .clickable(enabled = !isSubscribed && !isWorking) { onFollow() }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isWorking -> CircularProgressIndicator(
                color = PodColors.GoldBright,
                strokeWidth = 1.6.dp,
                modifier = Modifier.size(14.dp),
            )
            isSubscribed -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = PodColors.Green, modifier = Modifier.size(14.dp))
                Text("Following", style = PodType.label.copy(color = PodColors.Green, fontSize = 12.sp))
            }
            else -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = PodColors.GoldBright, modifier = Modifier.size(14.dp))
                Text("Follow", style = PodType.label.copy(color = PodColors.GoldBright, fontSize = 12.sp))
            }
        }
    }
}

@Composable
private fun QuickDiscoverPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(PodColors.Surface)
            .border(1.dp, PodColors.Border, RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = PodColors.Gold, modifier = Modifier.size(15.dp))
        Text(label, style = PodType.label.copy(color = PodColors.IvorySoft, fontSize = 12.sp))
    }
}
