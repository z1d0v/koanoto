package com.koanoto.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.koanoto.app.model.*
import com.koanoto.app.playback.SleepTimerMode
import com.koanoto.app.theme.PodColors
import com.koanoto.app.theme.PodType
import com.koanoto.app.ui.PodcastViewModel
import com.koanoto.app.ui.components.BrandMark
import com.koanoto.app.ui.components.EpisodeSeekBar
import com.koanoto.app.ui.components.HarmonicEqBars
import com.koanoto.app.ui.components.RichShowNotes
import com.koanoto.app.ui.components.shareEpisode
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    vm: PodcastViewModel,
    onCollapse: () -> Unit,
    onPullDownStart: () -> Unit = {},
    onPullDownDelta: (Float) -> Unit = {},
    onPullDownEnd: (Float) -> Unit = {},
) {
    val pb by vm.playback.collectAsState()
    val settings by vm.settings.collectAsState()
    val queuedIds by vm.queuedEpisodeIds.collectAsState()
    val haloColor by vm.haloColor.collectAsState()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val ep = pb.episode ?: return
    val isSaved = ep.id in queuedIds
    val animHalo by animateColorAsState(haloColor, tween(900), label = "halo")

    val inf = rememberInfiniteTransition(label = "haloPulse")
    val haloScale by inf.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(7500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "haloScale",
    )

    val scrollState = rememberScrollState()
    var sleepSheetOpen by remember { mutableStateOf(false) }

    // Reset scroll back to the top when switching episodes
    LaunchedEffect(ep.id) {
        scrollState.scrollTo(0)
    }

    // Pull-down-anywhere collapse when at the top of the Now Playing page;
    // seamless vertical scroll into Show Notes below when scrolling upward.
    val latestPullStart by rememberUpdatedState(onPullDownStart)
    val latestPullDelta by rememberUpdatedState(onPullDownDelta)
    val latestPullEnd by rememberUpdatedState(onPullDownEnd)
    val pullCollapseConnection = remember(scrollState) {
        object : NestedScrollConnection {
            private var pulling = false
            private var sawScrollThisGesture = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pulling && source == NestedScrollSource.UserInput) {
                    latestPullDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (consumed.y != 0f) {
                    sawScrollThisGesture = true
                }
                if (!pulling && !sawScrollThisGesture && scrollState.value == 0 && available.y > 0f) {
                    pulling = true
                    latestPullStart()
                    latestPullDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                sawScrollThisGesture = false
                if (pulling) {
                    pulling = false
                    latestPullEnd(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                sawScrollThisGesture = false
                return Velocity.Zero
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PodColors.Black)
            .nestedScroll(pullCollapseConnection),
    ) {
        val viewportHeight = maxHeight

        // Diffused breathing gallery spotlight behind hero artwork
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp)
                .size(360.dp)
                .scale(haloScale)
                .blur(74.dp)
                .background(
                    Brush.radialGradient(
                        listOf(
                            animHalo.copy(alpha = 0.28f),
                            animHalo.copy(alpha = 0.06f),
                            Color.Transparent,
                        )
                    ),
                    CircleShape,
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // ---- Full-Screen Primary Player Viewport ----
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewportHeight - 64.dp)
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Minimal top bar: Collapse left, Handle center, Share & Sleep right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { onCollapse() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close", tint = PodColors.IvorySoft, modifier = Modifier.size(28.dp))
                    }

                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(PodColors.Handle),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable { shareEpisode(context, ep, atPositionSec = pb.positionSec) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Share,
                                contentDescription = "Share episode",
                                tint = PodColors.IvorySoft,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (pb.sleepTimer.active) PodColors.GoldWash else Color.Transparent)
                                .clickable { sleepSheetOpen = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Bedtime,
                                contentDescription = "Sleep Timer",
                                tint = if (pb.sleepTimer.active) PodColors.GoldBright else PodColors.IvorySoft,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                }

                // Pure frameless hero artwork
                val cardShape = RoundedCornerShape(26.dp)
                val artUrl = ep.artworkFor(settings.artworkPreference)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .aspectRatio(1f)
                            .clip(cardShape)
                            .background(PodColors.Surface),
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
                            BrandMark(size = 84.dp)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .border(0.8.dp, PodColors.GlassStroke, cardShape),
                        )
                    }
                }

                // Editorial typography + Hairline timeline + Transport
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HarmonicEqBars(playing = pb.playing, height = 12.dp)
                        val kicker = when {
                            pb.buffering -> "Buffering"
                            pb.sleepTimer.active && pb.sleepTimer.mode == SleepTimerMode.DURATION ->
                                "Sleep · ${formatClock(pb.sleepTimer.remainingSec.toDouble())}"
                            pb.sleepTimer.mode == SleepTimerMode.END_OF_EPISODE -> "Sleep · End of episode"
                            ep.isDownloaded -> "Offline"
                            else -> "Playing"
                        }
                        Text(
                            text = kicker,
                            style = PodType.kicker,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = ep.title,
                            style = PodType.heroTitle.copy(fontSize = 24.sp, lineHeight = 30.sp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val canOpenShow = ep.showTitle.isNotBlank() && !ep.showTitle.equals("Local audio", ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .then(
                                    if (canOpenShow) {
                                        Modifier.clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            vm.openShowById(ep.showId)
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = ep.showTitle,
                                style = PodType.cardTitle.copy(fontSize = 16.sp, color = PodColors.Gold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (canOpenShow) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Open podcast",
                                    tint = PodColors.Gold.copy(alpha = 0.75f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    EpisodeSeekBar(
                        positionSec = pb.positionSec,
                        durationSec = pb.durationSec,
                        onSeek = { vm.seekTo(it) },
                    )

                    // Sculptural Frameless Transport Controls: fixed-size speed pill left, dead-center transport, Save toggle right
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(64.dp)
                                .height(38.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (pb.speed != 1.0f) PodColors.GoldWash else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (pb.speed != 1.0f) PodColors.BorderGold else PodColors.Border,
                                    RoundedCornerShape(999.dp),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    vm.cyclePlaybackSpeed()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = formatSpeed(pb.speed),
                                maxLines = 1,
                                softWrap = false,
                                style = PodType.mono.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (pb.speed != 1.0f) PodColors.GoldBright else PodColors.IvorySoft,
                                ),
                            )
                        }

                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            SkipCircleButton(isForward = false) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.skipBack()
                            }

                            Box(
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(CircleShape)
                                    .background(PodColors.GoldWash)
                                    .border(1.5.dp, PodColors.GoldBright, CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        vm.togglePlayPause()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (pb.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (pb.playing) "Pause" else "Play",
                                    tint = PodColors.GoldBright,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .offset(x = if (pb.playing) 0.dp else 1.5.dp),
                                )
                            }

                            SkipCircleButton(isForward = true) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.skipForward()
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(46.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    vm.toggleQueueMembership(ep)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = if (isSaved) "Remove from Saved" else "Save episode",
                                tint = if (isSaved) PodColors.GoldBright else PodColors.IvorySoft,
                                modifier = Modifier.size(23.dp),
                            )
                        }
                    }

                    // Quiet cue inviting vertical scroll down to Show Notes
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                scope.launch { scrollState.animateScrollTo(600) }
                            }
                            .padding(top = 6.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Show notes",
                            style = PodType.cardSub.copy(fontSize = 13.sp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Scroll to Show Notes",
                            tint = PodColors.Muted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // ---- Full-Width Show Notes Below the Fold ----
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 8.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                HorizontalDivider(color = PodColors.Border, thickness = 0.75.dp)
                Text("Show notes", style = PodType.kicker)
                if (ep.summary.isBlank()) {
                    Text(
                        text = "No show notes provided for this episode.",
                        style = PodType.bodyLight,
                    )
                } else {
                    RichShowNotes(
                        text = ep.summary,
                        style = PodType.bodyLight,
                        onJumpToSec = { sec -> vm.seekTo(sec) },
                    )
                }
            }
        }
    }

    // ---- Sleep Timer Sheet (durations + End of Episode) ----

    if (sleepSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { sleepSheetOpen = false },
            sheetState = sheetState,
            containerColor = PodColors.Surface,
            scrimColor = PodColors.Scrim,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Sleep timer (with fade-out)", style = PodType.kicker)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(15, 30, 45, 60).forEach { mins ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(PodColors.SurfaceElev)
                                .border(1.dp, PodColors.Border, RoundedCornerShape(14.dp))
                                .clickable { vm.setSleepMinutes(mins); sleepSheetOpen = false }
                                .padding(vertical = 15.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${mins}m", style = PodType.monoGold.copy(fontSize = 15.sp))
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PodColors.SurfaceElev)
                        .border(1.dp, PodColors.Border, RoundedCornerShape(14.dp))
                        .clickable { vm.setSleepEndOfEpisode(); sleepSheetOpen = false }
                        .padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("End of episode", style = PodType.cardTitle.copy(color = PodColors.Ivory, fontSize = 14.sp))
                }
                if (pb.sleepTimer.active) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(PodColors.DangerWash)
                            .clickable { vm.cancelSleepTimer(); sleepSheetOpen = false }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Turn off sleep timer", style = PodType.cardTitle.copy(color = PodColors.Danger, fontSize = 13.sp))
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun SkipCircleButton(
    isForward: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(50.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isForward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
            contentDescription = if (isForward) "Skip forward" else "Skip back",
            tint = PodColors.Ivory,
            modifier = Modifier.size(29.dp),
        )
    }
}
