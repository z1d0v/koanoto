package com.koanoto.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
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
    val recentSearches by vm.recentSearches.collectAsState()
    val searching by vm.searching.collectAsState()
    val shows by vm.shows.collectAsState()
    val queue by vm.queue.collectAsState()
    val settings by vm.settings.collectAsState()
    val queuedGuids by vm.queuedGuids.collectAsState()
    val subscribingUrls by vm.subscribingUrls.collectAsState()
    val preview by vm.discoverPreview.collectAsState()
    var unfollowTarget by remember { mutableStateOf<PodcastShow?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    var hadImeVisible by remember { mutableStateOf(false) }

    // Clear search field focus & blinking cursor whenever the soft keyboard closes
    LaunchedEffect(isImeVisible) {
        if (isImeVisible) {
            hadImeVisible = true
        } else if (hadImeVisible) {
            hadImeVisible = false
            focusManager.clearFocus(force = true)
        }
    }

    fun findSubscribedShow(item: DirectoryPodcast, parsedShow: PodcastShow? = null): PodcastShow? {
        return shows.firstOrNull { sub ->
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

    // Full-screen Discover Show Detail (mirrors Subs -> Show Detail, with swipe-left to Save)
    val activePreview = preview
    if (activePreview != null) {
        val subMatch = findSubscribedShow(activePreview.item, activePreview.parsed?.show)
        BackHandler { vm.closeDiscoverPreview() }
        DiscoverShowDetailScreen(
            state = activePreview,
            isSubscribed = subMatch != null,
            isWorking = activePreview.item.feedUrl.trim() in subscribingUrls,
            queuedGuids = queuedGuids,
            artworkPreference = settings.artworkPreference,
            onBack = { vm.closeDiscoverPreview() },
            onFollow = { vm.subscribe(activePreview.item.feedUrl, activePreview.item.artworkUrl) },
            onUnfollow = { if (subMatch != null) unfollowTarget = subMatch },
            onQueueEpisode = { show, ep -> vm.queueDiscoverEpisode(show, ep) },
            onPlayEpisode = { show, ep -> vm.playDiscoverEpisode(show, ep) },
        )
    } else {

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
                        IconButton(onClick = {
                            vm.updateSearchQuery("")
                            focusManager.clearFocus()
                            keyboard?.hide()
                        }) {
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
                        focusManager.clearFocus()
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

        if (query.trim().length >= 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Search results",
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
        }

        if (query.trim().length < 2) {
            if (recentSearches.isEmpty()) {
                Spacer(modifier = Modifier.weight(1f))
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                ) {
                    item {
                        Text(
                            text = "Recent searches",
                            style = PodType.kicker,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                    items(recentSearches, key = { "recent-q-$it" }) { term ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.updateSearchQuery(term)
                                    vm.performSearch()
                                    keyboard?.hide()
                                    focusManager.clearFocus()
                                }
                                .padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = PodColors.Muted,
                                modifier = Modifier.size(19.dp),
                            )
                            Text(
                                text = term,
                                style = PodType.cardTitle.copy(fontSize = 15.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { vm.removeRecentSearch(term) },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove",
                                    tint = PodColors.Muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        } else if (results.isEmpty() && !searching) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("No shows found", style = PodType.cardTitle)
                Text("Try another keyword or add the podcast's RSS feed directly.", style = PodType.cardSub)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                itemsIndexed(results, key = { idx, item -> "${item.feedUrl}#$idx" }) { _, item ->
                    val subMatch = findSubscribedShow(item)
                    val isSubscribed = subMatch != null
                    val isWorking = item.feedUrl.trim() in subscribingUrls

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                vm.recordSearchHistory(query)
                                keyboard?.hide()
                                focusManager.clearFocus()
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
                            onClick = {
                                if (subMatch != null) unfollowTarget = subMatch
                                else vm.subscribe(item.feedUrl, item.artworkUrl)
                            },
                        )
                    }
                }
            }
        }
    }
    }

    unfollowTarget?.let { target ->
        val savedCount = remember(queue, target.id) { queue.count { it.episode.showId == target.id } }
        var deleteSaved by remember(target.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { unfollowTarget = null },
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
                        unfollowTarget = null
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
                TextButton(onClick = { unfollowTarget = null }) {
                    Text("Cancel", style = PodType.label.copy(color = PodColors.Muted))
                }
            },
        )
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

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun DiscoverShowDetailScreen(
    state: DiscoverPreviewState,
    isSubscribed: Boolean,
    isWorking: Boolean,
    queuedGuids: Set<String>,
    artworkPreference: ArtworkPreference,
    onBack: () -> Unit,
    onFollow: () -> Unit,
    onUnfollow: () -> Unit,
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
    var actionEpisode by remember { mutableStateOf<Episode?>(null) }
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
                onClick = { if (isSubscribed) onUnfollow() else onFollow() },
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
                    itemsIndexed(episodes, key = { idx, ep -> "${ep.guid}#$idx" }) { _, ep ->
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
                                    .combinedClickable(
                                        onClick = { notesEpisode = ep },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            actionEpisode = ep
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
                                            style = PodType.cardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val epMeta = listOf(
                                            formatDurationShort(ep.durationSec),
                                            formatRelativeDate(ep.publishedAt),
                                        ).filter { it.isNotBlank() }.joinToString(" · ")
                                        if (epMeta.isNotBlank()) {
                                            Text(epMeta, style = PodType.cardSub.copy(fontSize = 13.sp))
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
                                        modifier = Modifier.size(44.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isQueued) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                            contentDescription = if (isQueued) "Saved" else "Save",
                                            tint = if (isQueued) PodColors.GoldBright else PodColors.Gold,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                            }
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

    actionEpisode?.let { ep ->
        val isQueued = ep.guid in queuedGuids
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { actionEpisode = null },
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
                Text(resolvedShow.title, style = PodType.kicker, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(ep.title, style = PodType.cardTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                HorizontalDivider(
                    color = PodColors.Border,
                    thickness = 0.75.dp,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
                DiscoverEpisodeActionRow(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Play",
                    tint = PodColors.GoldBright,
                    onClick = {
                        actionEpisode = null
                        onPlayEpisode(resolvedShow, ep)
                    },
                )
                DiscoverEpisodeActionRow(
                    icon = if (isQueued) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkAdd,
                    label = if (isQueued) "Saved" else "Save",
                    tint = if (isQueued) PodColors.GoldBright else PodColors.Ivory,
                    onClick = {
                        actionEpisode = null
                        onQueueEpisode(resolvedShow, ep)
                    },
                )
                DiscoverEpisodeActionRow(
                    icon = if (isSubscribed) Icons.Rounded.RemoveCircleOutline else Icons.Rounded.Add,
                    label = if (isSubscribed) "Unfollow ${resolvedShow.title}" else "Follow ${resolvedShow.title}",
                    tint = if (isSubscribed) PodColors.Danger else PodColors.Ivory,
                    enabled = !isWorking,
                    onClick = {
                        actionEpisode = null
                        if (isSubscribed) onUnfollow() else onFollow()
                    },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun DiscoverEpisodeActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 8.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, style = PodType.cardTitle.copy(color = tint), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FollowButtonPill(
    isSubscribed: Boolean,
    isWorking: Boolean,
    onClick: () -> Unit,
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
            .clickable(enabled = !isWorking) { onClick() }
            .padding(horizontal = 15.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isWorking -> CircularProgressIndicator(
                color = PodColors.GoldBright,
                strokeWidth = 1.8.dp,
                modifier = Modifier.size(16.dp),
            )
            isSubscribed -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = PodColors.Green, modifier = Modifier.size(16.dp))
                Text("Following", style = PodType.label.copy(color = PodColors.Green, fontSize = 13.sp))
            }
            else -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = PodColors.GoldBright, modifier = Modifier.size(16.dp))
                Text("Follow", style = PodType.label.copy(color = PodColors.GoldBright, fontSize = 13.sp))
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
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(icon, contentDescription = null, tint = PodColors.Gold, modifier = Modifier.size(18.dp))
        Text(label, style = PodType.label.copy(color = PodColors.IvorySoft, fontSize = 14.sp))
    }
}
