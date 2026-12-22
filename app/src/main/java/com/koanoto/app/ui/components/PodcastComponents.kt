package com.koanoto.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import coil.compose.AsyncImage
import com.koanoto.app.model.*
import com.koanoto.app.playback.PlaybackState
import com.koanoto.app.theme.PodColors
import com.koanoto.app.theme.PodType

/**
 * Flat 2D champagne-gold Koanoto "Fine Receiver" mark:
 * open lower-left receiver arc catching two concentric incoming broadcast waves onto a focal dot.
 */
@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    color: Color = PodColors.Gold,
) {
    Canvas(modifier = modifier.size(size)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension / 2f
        val outerR = r * 0.84f
        val innerR = r * 0.52f

        // Lower-left receiver arc (42° -> 234°, 192° sweep)
        drawArc(
            color = color,
            startAngle = 42f,
            sweepAngle = 192f,
            useCenter = false,
            topLeft = Offset(c.x - outerR, c.y - outerR),
            size = Size(outerR * 2f, outerR * 2f),
            style = Stroke(width = r * 0.13f, cap = StrokeCap.Butt),
        )
        // Outer incoming signal wave (upper-right quadrant)
        drawArc(
            color = color,
            startAngle = 270f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(c.x - outerR, c.y - outerR),
            size = Size(outerR * 2f, outerR * 2f),
            style = Stroke(width = r * 0.085f, cap = StrokeCap.Butt),
        )
        // Inner incoming signal wave (upper-right quadrant)
        drawArc(
            color = color,
            startAngle = 270f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(c.x - innerR, c.y - innerR),
            size = Size(innerR * 2f, innerR * 2f),
            style = Stroke(width = r * 0.09f, cap = StrokeCap.Butt),
        )
        // Poised focal dot
        drawCircle(
            color = color,
            radius = r * 0.20f,
            center = c,
        )
    }
}

/**
 * Calm 3-bar champagne-gold harmonic equalizer (freezes cleanly when paused).
 */
@Composable
fun HarmonicEqBars(
    playing: Boolean,
    modifier: Modifier = Modifier,
    color: Color = PodColors.GoldBright,
    height: Dp = 12.dp,
) {
    val inf = rememberInfiniteTransition(label = "eq")
    val b1 by inf.animateFloat(
        initialValue = 0.28f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(620, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b1",
    )
    val b2 by inf.animateFloat(
        initialValue = 0.92f, targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(490, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b2",
    )
    val b3 by inf.animateFloat(
        initialValue = 0.42f, targetValue = 0.88f,
        animationSpec = infiniteRepeatable(tween(740, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b3",
    )

    val vals = if (playing) listOf(b1, b2, b3) else listOf(0.28f, 0.28f, 0.28f)
    val barColor = if (playing) color else color.copy(alpha = 0.45f)

    Canvas(modifier = modifier.size(width = 14.dp, height = height)) {
        val barW = size.width / 5f
        vals.forEachIndexed { idx, frac ->
            val h = size.height * frac
            val x = idx * (barW * 1.9f)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}

/**
 * Minimal status indicator for every episode:
 * - NEW: filled champagne-gold dot
 * - IN_PROGRESS: hollow champagne-gold ring
 * - PLAYED: subtle muted checkmark
 */
@Composable
fun EpisodeStatusIndicator(
    state: EpisodeState,
    modifier: Modifier = Modifier,
) {
    when (state) {
        EpisodeState.NEW -> {
            Box(
                modifier = modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(PodColors.GoldBright),
            )
        }
        EpisodeState.IN_PROGRESS -> {
            Box(
                modifier = modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .border(1.6.dp, PodColors.Gold, CircleShape),
            )
        }
        EpisodeState.PLAYED -> {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Listened",
                tint = PodColors.Green,
                modifier = modifier.size(12.dp),
            )
        }
        EpisodeState.ARCHIVED -> {
            Box(
                modifier = modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(PodColors.MutedDim),
            )
        }
    }
}

@Composable
fun TabHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 10.dp)
            .height(42.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = PodType.pageTitle)
        trailing()
    }
}

@Composable
fun SortOrderButton(
    label: String,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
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
            text = label,
            style = PodType.label.copy(color = PodColors.GoldBright, fontSize = 14.sp),
        )
    }
}

@Composable
fun ArtworkThumbnail(
    url: String,
    contentDescription: String,
    size: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    fallbackMarkSize: Dp = (size * 0.42f).coerceIn(18.dp, 36.dp),
    backgroundColor: Color = PodColors.SurfaceElev,
    borderColor: Color? = null,
    borderWidth: Dp = 0.75.dp,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(backgroundColor)
            .then(
                if (borderColor != null) Modifier.border(borderWidth, borderColor, shape)
                else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            BrandMark(size = fallbackMarkSize)
        }
        overlay()
    }
}

@Composable
fun SelectionCheckOverlay(selected: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (selected) 0.48f else 0.24f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) PodColors.Gold else Color.Black.copy(alpha = 0.45f))
                .border(
                    1.5.dp,
                    if (selected) PodColors.GoldBright else Color.White.copy(alpha = 0.8f),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = PodColors.OnGold,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
fun BoxScope.PlayBadgeOverlay(isPlaying: Boolean) {
    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(4.dp)
            .size(20.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.68f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = if (isPlaying) PodColors.GoldBright else Color.White,
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
fun BoxScope.DownloadedBadgeOverlay(
    isDownloaded: Boolean,
    downloadFraction: Float?,
) {
    when {
        downloadFraction != null -> {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.74f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { downloadFraction.coerceIn(0.05f, 1f) },
                    color = PodColors.GoldBright,
                    trackColor = Color.White.copy(alpha = 0.22f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(17.dp),
                )
                Icon(
                    imageVector = Icons.Rounded.ArrowDownward,
                    contentDescription = "Downloading",
                    tint = PodColors.GoldBright,
                    modifier = Modifier.size(10.dp),
                )
            }
        }
        isDownloaded -> {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DownloadDone,
                    contentDescription = "Downloaded",
                    tint = PodColors.Green,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
fun UnfollowShowDialog(
    showTitle: String,
    savedCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (deleteSaved: Boolean) -> Unit,
) {
    var deleteSaved by remember(showTitle) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PodColors.SurfaceElev,
        title = { Text("Unfollow $showTitle?", style = PodType.cardTitle.copy(fontSize = 20.sp)) },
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
            TextButton(onClick = { onConfirm(deleteSaved) }) {
                Text(
                    text = if (deleteSaved) "Unfollow & delete" else "Unfollow",
                    style = PodType.label.copy(color = PodColors.Danger),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = PodType.label.copy(color = PodColors.Muted))
            }
        },
    )
}

@Composable
fun podSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = PodColors.OnGold,
    checkedTrackColor = PodColors.Gold,
    uncheckedThumbColor = PodColors.Muted,
    uncheckedTrackColor = PodColors.SurfaceElev,
    uncheckedBorderColor = PodColors.Border,
)

@Composable
private fun DownloadActionButton(
    isDownloaded: Boolean,
    downloadFraction: Float?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = downloadFraction == null) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            downloadFraction != null -> {
                CircularProgressIndicator(
                    progress = { downloadFraction.coerceIn(0.05f, 1f) },
                    color = PodColors.GoldBright,
                    trackColor = PodColors.Track,
                    strokeWidth = 2.2.dp,
                    modifier = Modifier.size(21.dp),
                )
            }
            isDownloaded -> {
                Icon(
                    imageVector = Icons.Rounded.DownloadDone,
                    contentDescription = "Downloaded",
                    tint = PodColors.Green,
                    modifier = Modifier.size(23.dp),
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download",
                    tint = PodColors.Muted,
                    modifier = Modifier.size(23.dp),
                )
            }
        }
    }
}

/**
 * Capstan/Media-Hub concentric mini-player:
 * 54dp square art (10dp radius + 10dp inset = 20dp card), inline inset progress rail + time left,
 * frameless gold Play/Pause glyph, and 1:1 pull-up expansion with VelocityTracker.
 */
@Composable
fun FloatingMiniPlayer(
    playback: PlaybackState,
    artworkPreference: ArtworkPreference = ArtworkPreference.EPISODE,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onPullUpStart: () -> Unit = {},
    onPullUpDelta: (Float) -> Unit = {},
    onPullUpEnd: (Float) -> Unit = {},
) {
    val ep = playback.episode ?: return
    val haptic = LocalHapticFeedback.current
    val hasProgress = playback.durationSec > 1.0
    val totalSec = playback.durationSec.toLong().coerceAtLeast(0L)
    val elapsedSec = playback.positionSec.toLong().coerceIn(0L, totalSec)
    val remainingSec = (totalSec - elapsedSec).coerceAtLeast(0L)
    val progressFrac = if (hasProgress) {
        (playback.positionSec / playback.durationSec).toFloat().coerceIn(0f, 1f)
    } else 0f
    val remainingLabel = if (hasProgress) {
        "-${formatClock(remainingSec.toDouble())}"
    } else ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PodColors.Surface),
    ) {
        HorizontalDivider(color = PodColors.Border, thickness = 0.75.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(ep.id) {
                    val slopPx = 10.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var pulling = false
                        var totalDx = 0f
                        var totalDy = 0f
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (pulling) {
                                    onPullUpEnd(tracker.calculateVelocity().y)
                                }
                                break
                            }
                            val delta = change.positionChange()
                            totalDx += delta.x
                            totalDy += delta.y
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!pulling) {
                                if (abs(totalDy) >= slopPx && abs(totalDy) >= abs(totalDx) && totalDy < 0f) {
                                    pulling = true
                                    onPullUpStart()
                                    onPullUpDelta(totalDy)
                                    change.consume()
                                }
                            } else {
                                onPullUpDelta(delta.y)
                                change.consume()
                            }
                        }
                    }
                }
                .clickable { onExpand() }
                .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 52dp square artwork
            ArtworkThumbnail(
                url = ep.artworkFor(artworkPreference),
                contentDescription = ep.title,
                size = 52.dp,
                cornerRadius = 10.dp,
                fallbackMarkSize = 24.dp,
                backgroundColor = PodColors.Black,
            )

        // Right column: Title + Show + delicate inset Capstan progress rail & remaining time
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (hasProgress) 3.dp else 2.dp),
        ) {
            Text(
                text = ep.title,
                style = PodType.cardTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(
                    iterations = if (playback.playing) Int.MAX_VALUE else 0,
                    repeatDelayMillis = 3500,
                    initialDelayMillis = 2400,
                    velocity = 28.dp,
                ),
            )
            if (ep.showTitle.isNotBlank()) {
                Text(
                    text = ep.showTitle,
                    style = PodType.cardSub.copy(fontSize = 12.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (hasProgress) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(PodColors.Track),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFrac)
                                .fillMaxHeight()
                                .background(PodColors.Gold),
                        )
                    }
                    if (remainingLabel.isNotBlank()) {
                        Text(
                            text = remainingLabel,
                            style = PodType.mono.copy(fontSize = 12.sp, color = PodColors.Muted),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Clean frameless champagne-gold Play/Pause glyph (Media Hub / Capstan style)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTogglePlay()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playback.playing) "Pause" else "Play",
                tint = PodColors.Gold,
                modifier = Modifier
                    .size(30.dp)
                    .offset(x = if (playback.playing) 0.dp else 1.5.dp),
            )
        }
        }
    }
}

@Composable
fun BottomDockBar(
    activeTab: AppTab,
    onSelect: (AppTab) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val items = listOf(
        AppTab.INBOX to Icons.Rounded.Inbox,
        AppTab.QUEUE to Icons.Rounded.Bookmark,
        AppTab.SUBS to Icons.Rounded.GridView,
        AppTab.DISCOVER to Icons.Rounded.Search,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PodColors.Black)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(color = PodColors.Border, thickness = 0.75.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            items.forEach { (tab, icon) ->
                val selected = tab == activeTab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(tab)
                        }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tab.label,
                        tint = if (selected) PodColors.Gold else PodColors.Muted,
                        modifier = Modifier.size(28.dp),
                    )
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(if (selected) PodColors.Gold else Color.Transparent),
                    )
                }
            }
        }
    }
}

/**
 * Precision tactile swipe row with deliberate 38% width commit threshold, live detent haptic + icon pop,
 * smooth off-screen glide + height collapse on dismiss, or spring snap-back for non-dismissive actions.
 */
@Composable
fun TactileSwipeRow(
    modifier: Modifier = Modifier,
    enableSwipeRight: Boolean = false,
    enableSwipeLeft: Boolean = false,
    dismissOnRight: Boolean = true,
    dismissOnLeft: Boolean = true,
    rightLabel: String = "Remove",
    rightIcon: ImageVector = Icons.Rounded.DeleteOutline,
    rightColor: Color = PodColors.Danger,
    leftLabel: String = "Save",
    leftIcon: ImageVector = Icons.Rounded.BookmarkAdd,
    leftColor: Color = PodColors.GoldBright,
    onSwipeRight: () -> Unit = {},
    onSwipeLeft: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val offsetX = remember { Animatable(0f) }
    var rowWidthPx by remember { mutableFloatStateOf(1f) }
    var collapsed by remember { mutableStateOf(false) }
    var committing by remember { mutableStateOf(false) }
    var wasPastThreshold by remember { mutableStateOf(false) }

    val thresholdPx = (rowWidthPx * 0.38f).coerceAtLeast(1f)
    val currentX = offsetX.value
    val isRight = currentX > 0f
    val isLeft = currentX < 0f
    val pastThreshold = abs(currentX) >= thresholdPx

    LaunchedEffect(pastThreshold) {
        if (pastThreshold && !wasPastThreshold && !committing) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        wasPastThreshold = pastThreshold
    }

    val iconScale by animateFloatAsState(
        targetValue = if (pastThreshold) 1.18f else 0.88f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "swipeIconScale",
    )

    AnimatedVisibility(
        visible = !collapsed,
        exit = shrinkVertically(tween(220, easing = FastOutSlowInEasing)) + fadeOut(tween(150)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { if (it.width > 0) rowWidthPx = it.width.toFloat() },
        ) {
            // Reveal background behind the sliding row
            if (abs(currentX) > 2f) {
                val frac = (abs(currentX) / thresholdPx).coerceIn(0f, 1f)
                val bg = when {
                    isRight -> rightColor.copy(alpha = if (pastThreshold) 0.28f else 0.12f * frac)
                    isLeft -> leftColor.copy(alpha = if (pastThreshold) 0.28f else 0.12f * frac)
                    else -> Color.Transparent
                }
                val contentAlpha = if (pastThreshold) 1f else (0.45f + 0.45f * frac)

                Row(
                    modifier = Modifier
                        .matchParentSize()
                        .background(bg)
                        .padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (isRight) Arrangement.Start else Arrangement.End,
                ) {
                    if (isRight) {
                        Icon(
                            imageVector = rightIcon,
                            contentDescription = rightLabel,
                            tint = rightColor.copy(alpha = contentAlpha),
                            modifier = Modifier.size(22.dp).scale(iconScale),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = rightLabel,
                            style = PodType.cardTitle.copy(
                                fontSize = 13.sp,
                                color = rightColor.copy(alpha = contentAlpha),
                            ),
                        )
                    } else if (isLeft) {
                        Text(
                            text = leftLabel,
                            style = PodType.cardTitle.copy(
                                fontSize = 13.sp,
                                color = leftColor.copy(alpha = contentAlpha),
                            ),
                        )
                        Spacer(Modifier.width(9.dp))
                        Icon(
                            imageVector = leftIcon,
                            contentDescription = leftLabel,
                            tint = leftColor.copy(alpha = contentAlpha),
                            modifier = Modifier.size(22.dp).scale(iconScale),
                        )
                    }
                }
            }

            // Foreground sliding row
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .pointerInput(enableSwipeRight, enableSwipeLeft, committing) {
                        if (committing) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (committing) return@detectHorizontalDragGestures
                                fun commitSwipe(directionSign: Float, dismiss: Boolean, action: () -> Unit) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (dismiss) {
                                        committing = true
                                        scope.launch {
                                            offsetX.animateTo(directionSign * rowWidthPx, tween(190, easing = FastOutSlowInEasing))
                                            collapsed = true
                                            delay(220)
                                            action()
                                        }
                                    } else {
                                        action()
                                        scope.launch {
                                            offsetX.animateTo(
                                                0f,
                                                spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                                            )
                                        }
                                    }
                                }
                                val x = offsetX.value
                                when {
                                    enableSwipeRight && x >= thresholdPx -> commitSwipe(1f, dismissOnRight, onSwipeRight)
                                    enableSwipeLeft && x <= -thresholdPx -> commitSwipe(-1f, dismissOnLeft, onSwipeLeft)
                                    else -> {
                                        // Partial swipe: bounce cleanly back without triggering
                                        scope.launch {
                                            offsetX.animateTo(
                                                0f,
                                                spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium),
                                            )
                                        }
                                    }
                                }
                            },
                            onDragCancel = {
                                if (!committing) {
                                    scope.launch {
                                        offsetX.animateTo(
                                            0f,
                                            spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium),
                                        )
                                    }
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                if (committing) return@detectHorizontalDragGestures
                                val nextRaw = offsetX.value + dragAmount
                                val minX = if (enableSwipeLeft) -rowWidthPx * 0.75f else 0f
                                val maxX = if (enableSwipeRight) rowWidthPx * 0.75f else 0f
                                val clamped = nextRaw.coerceIn(minX, maxX)
                                if (clamped != offsetX.value) {
                                    change.consume()
                                    scope.launch { offsetX.snapTo(clamped) }
                                }
                            },
                        )
                    },
            ) {
                content()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EpisodeRow(
    episode: Episode,
    isPlayingNow: Boolean,
    isQueued: Boolean,
    downloadFraction: Float?,
    showDownloadButton: Boolean = false,
    artworkPreference: ArtworkPreference = ArtworkPreference.EPISODE,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onPlay: () -> Unit,
    onOpenNotes: () -> Unit = onPlay,
    onLongPress: (() -> Unit)? = null,
    onQuickQueue: () -> Unit,
    onToggleDownload: () -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) PodColors.GoldWash else PodColors.Black)
            .combinedClickable(
                onClick = { onOpenNotes() },
                onLongClick = onLongPress?.let { cb ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        cb()
                    }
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
                url = episode.artworkFor(artworkPreference),
                contentDescription = if (selectionMode) episode.title else "Play ${episode.title}",
                size = 62.dp,
                cornerRadius = 14.dp,
                fallbackMarkSize = 26.dp,
                borderColor = if (isSelected || isPlayingNow) PodColors.GoldBright else PodColors.Border,
                borderWidth = if (isSelected || isPlayingNow) 1.5.dp else 0.75.dp,
                modifier = if (!selectionMode) {
                    Modifier.clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPlay()
                    }
                } else {
                    Modifier
                },
            ) {
                if (selectionMode) {
                    SelectionCheckOverlay(selected = isSelected)
                } else {
                    PlayBadgeOverlay(isPlaying = isPlayingNow)
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = episode.title,
                    style = PodType.cardTitle.copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = when {
                            isPlayingNow -> PodColors.GoldBright
                            episode.state == EpisodeState.PLAYED -> PodColors.Muted
                            else -> PodColors.Ivory
                        },
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (episode.showTitle.isNotBlank()) {
                    Text(
                        text = episode.showTitle,
                        style = PodType.cardSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EpisodeStatusIndicator(state = episode.state)
                    val meta = episode.formatMetaLine()
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = PodType.cardSub.copy(
                                fontSize = 13.sp,
                                color = if (isPlayingNow) PodColors.Gold else PodColors.Muted,
                            ),
                        )
                    }
                    if (!showDownloadButton && episode.isDownloaded) {
                        Icon(
                            Icons.Rounded.DownloadDone,
                            contentDescription = "Downloaded",
                            tint = PodColors.Green,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    if (downloadFraction != null && !showDownloadButton) {
                        Text(
                            text = "${(downloadFraction * 100).toInt()}%",
                            style = PodType.monoGold.copy(fontSize = 12.sp),
                        )
                    }
                }
            }

            if (!selectionMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onQuickQueue()
                        },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = if (isQueued) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = if (isQueued) "Saved" else "Save episode",
                            tint = if (isQueued) PodColors.GoldBright else PodColors.Gold,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    if (showDownloadButton) {
                        DownloadActionButton(
                            isDownloaded = episode.isDownloaded,
                            downloadFraction = downloadFraction,
                            onClick = onToggleDownload,
                        )
                    }
                }
            }
        }

        if (episode.progressFrac > 0.01f && episode.state != EpisodeState.PLAYED) {
            EpisodeProgressBar(fraction = episode.progressFrac)
        }
    }
}

@Composable
fun EpisodeProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .clip(CircleShape)
            .background(PodColors.Track),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(PodColors.Gold),
        )
    }
}

@Composable
fun EpisodeSeekBar(
    positionSec: Double,
    durationSec: Double,
    onSeek: (Double) -> Unit,
) {
    val safeDur = durationSec.coerceAtLeast(1.0)
    var dragging by remember { mutableStateOf(false) }
    var draftSec by remember { mutableDoubleStateOf(positionSec) }
    val shown = if (dragging) draftSec else positionSec.coerceIn(0.0, safeDur)
    val totalSec = durationSec.toLong().coerceAtLeast(0L)
    val elapsedSec = shown.toLong().coerceIn(0L, totalSec.coerceAtLeast(shown.toLong()))
    val remainingSec = (totalSec - elapsedSec).coerceAtLeast(0L)

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Slider(
            value = shown.toFloat().coerceIn(0f, safeDur.toFloat()),
            onValueChange = {
                dragging = true
                draftSec = it.toDouble()
            },
            onValueChangeFinished = {
                dragging = false
                onSeek(draftSec)
            },
            valueRange = 0f..safeDur.toFloat(),
            modifier = Modifier.fillMaxWidth().height(28.dp),
            colors = SliderDefaults.colors(
                thumbColor = PodColors.GoldBright,
                activeTrackColor = PodColors.Gold,
                inactiveTrackColor = PodColors.Track,
            ),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(formatClock(elapsedSec.toDouble()), style = PodType.mono.copy(fontSize = 14.sp))
            Text("-${formatClock(remainingSec.toDouble())}", style = PodType.mono.copy(fontSize = 14.sp))
        }
    }
}

fun shareEpisode(context: android.content.Context, episode: Episode, atPositionSec: Double? = null) {
    val header = listOf(episode.showTitle, episode.title)
        .filter { it.isNotBlank() }
        .joinToString(" — ")
    val tsLine = atPositionSec?.takeIf { it > 5.0 }?.let { "At ${formatClock(it)}" }
    val link = episode.episodeUrl.ifBlank { episode.audioUrl }
    val body = listOfNotNull(header, tsLine, link.takeIf { it.isNotBlank() }).joinToString("\n")
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_SUBJECT, header)
        putExtra(android.content.Intent.EXTRA_TEXT, body)
    }
    runCatching {
        context.startActivity(android.content.Intent.createChooser(intent, "Share episode"))
    }
}

@Composable
fun RichShowNotes(
    text: String,
    style: TextStyle = PodType.bodyLight.copy(fontSize = 15.sp, lineHeight = 22.sp),
    onJumpToSec: ((Double) -> Unit)? = null,
) {
    val gold = PodColors.GoldBright
    val linkStyle = TextLinkStyles(
        style = SpanStyle(
            color = gold,
            textDecoration = TextDecoration.Underline,
        )
    )
    val tsStyle = TextLinkStyles(
        style = SpanStyle(
            color = gold,
            fontWeight = FontWeight.SemiBold,
        )
    )
    val annotated = remember(text, gold, onJumpToSec != null) {
        val spans = RichNoteParser.tokenize(text)
        buildAnnotatedString {
            spans.forEach { span ->
                when (span) {
                    is RichNoteSpan.Plain -> append(span.text)
                    is RichNoteSpan.Link -> withLink(LinkAnnotation.Url(span.url, styles = linkStyle)) {
                        append(span.label)
                    }
                    is RichNoteSpan.Timestamp -> {
                        if (onJumpToSec != null) {
                            withLink(
                                LinkAnnotation.Clickable(
                                    tag = "ts:${span.seconds}",
                                    styles = tsStyle,
                                    linkInteractionListener = { onJumpToSec(span.seconds) },
                                )
                            ) {
                                append(span.label)
                            }
                        } else {
                            append(span.label)
                        }
                    }
                }
            }
        }
    }
    SelectionContainer {
        Text(text = annotated, style = style)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeNotesSheet(
    episode: Episode,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    isQueued: Boolean = false,
    onToggleQueue: (() -> Unit)? = null,
    onToggleDownload: (() -> Unit)? = null,
    onTogglePlayed: (() -> Unit)? = null,
    onJumpToSec: ((Double) -> Unit)? = null,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PodColors.Surface,
        scrimColor = PodColors.Scrim,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (episode.showTitle.isNotBlank()) {
                Text(episode.showTitle, style = PodType.kicker)
            }
            Text(episode.title, style = PodType.heroTitle.copy(fontSize = 20.sp))
            val meta = episode.formatMetaLine(includeRemaining = false)
            if (meta.isNotBlank()) {
                Text(meta, style = PodType.mono.copy(fontSize = 12.sp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(PodColors.Gold)
                        .clickable { onDismiss(); onPlay() }
                        .padding(horizontal = 20.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = PodColors.OnGold, modifier = Modifier.size(20.dp))
                    Text("Play", style = PodType.cardTitle.copy(color = PodColors.OnGold, fontSize = 14.sp))
                }
                if (onToggleQueue != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PodColors.GoldWash)
                            .border(1.dp, PodColors.BorderGold, RoundedCornerShape(999.dp))
                            .clickable { onToggleQueue() }
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (isQueued) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            tint = PodColors.GoldBright,
                            modifier = Modifier.size(19.dp),
                        )
                        Text(
                            text = if (isQueued) "Saved" else "Save",
                            style = PodType.cardTitle.copy(color = PodColors.GoldBright, fontSize = 14.sp),
                        )
                    }
                }
                if (onToggleDownload != null) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(PodColors.SurfaceElev)
                            .border(1.dp, PodColors.Border, CircleShape)
                            .clickable { onToggleDownload() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (episode.isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.ArrowDownward,
                            contentDescription = if (episode.isDownloaded) "Remove download" else "Download",
                            tint = if (episode.isDownloaded) PodColors.Green else PodColors.IvorySoft,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
                if (onTogglePlayed != null) {
                    val isPlayed = episode.state == EpisodeState.PLAYED
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(PodColors.SurfaceElev)
                            .border(1.dp, PodColors.Border, CircleShape)
                            .clickable { onTogglePlayed() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlayed) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline,
                            contentDescription = if (isPlayed) "Mark unplayed" else "Mark listened",
                            tint = if (isPlayed) PodColors.Green else PodColors.IvorySoft,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(PodColors.SurfaceElev)
                        .border(1.dp, PodColors.Border, CircleShape)
                        .clickable { shareEpisode(context, episode) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share episode",
                        tint = PodColors.IvorySoft,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            HorizontalDivider(color = PodColors.Border, thickness = 0.75.dp)
            Text("Show notes", style = PodType.kicker)
            if (episode.summary.isBlank()) {
                Text(
                    text = "No show notes provided for this episode.",
                    style = PodType.bodyLight.copy(fontSize = 15.sp, lineHeight = 22.sp),
                )
            } else {
                RichShowNotes(
                    text = episode.summary,
                    style = PodType.bodyLight.copy(fontSize = 15.sp, lineHeight = 22.sp),
                    onJumpToSec = onJumpToSec?.let { jump ->
                        { sec -> onDismiss(); jump(sec) }
                    },
                )
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}
