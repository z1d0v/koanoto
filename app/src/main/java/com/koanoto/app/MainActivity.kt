package com.koanoto.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.koanoto.app.data.LocalAudioImporter
import com.koanoto.app.model.AppTab
import com.koanoto.app.model.DirectoryPodcast
import com.koanoto.app.theme.DarkPodPalette
import com.koanoto.app.theme.KoanotoTheme
import com.koanoto.app.theme.LightPodPalette
import com.koanoto.app.theme.PodColors
import com.koanoto.app.theme.PodType
import com.koanoto.app.theme.resolveIsDark
import com.koanoto.app.ui.PodcastViewModel
import com.koanoto.app.ui.components.BottomDockBar
import com.koanoto.app.ui.components.FloatingMiniPlayer
import com.koanoto.app.ui.screens.*
import kotlinx.coroutines.launch
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private val vm: PodcastViewModel by viewModels()

    private val notifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    private val importAudioLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importLocalAudio(uri)
        }
    }

    private val importOpmlLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        readTextFromUri(uri, emptyMessage = "Empty OPML file", errorMessage = "Could not read OPML file") {
            vm.importOpml(it)
        }
    }

    private val exportOpmlLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/x-opml")
    ) { uri ->
        writeTextToUri(uri, successMessage = "OPML exported", errorMessage = "Could not export OPML") {
            vm.exportOpmlXml()
        }
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        writeTextToUri(uri, successMessage = "Backup saved", errorMessage = "Could not save backup") {
            vm.exportBackupJson()
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        readTextFromUri(uri, emptyMessage = "Empty backup file", errorMessage = "Could not read backup file") {
            vm.importBackupJson(it)
        }
    }

    private val exportLogLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        writeTextToUri(uri, successMessage = "Debug log exported", errorMessage = "Could not export log") {
            vm.exportDebugLog()
        }
    }

    private fun readTextFromUri(
        uri: android.net.Uri?,
        emptyMessage: String,
        errorMessage: String,
        onLoaded: (String) -> Unit,
    ) {
        if (uri == null) return
        runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.onSuccess { text ->
            if (!text.isNullOrBlank()) onLoaded(text) else vm.showToast(emptyMessage)
        }.onFailure {
            vm.showToast(errorMessage)
        }
    }

    private fun writeTextToUri(
        uri: android.net.Uri?,
        successMessage: String,
        errorMessage: String,
        produce: () -> String,
    ) {
        if (uri == null) return
        runCatching {
            val content = produce()
            contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
        }.onSuccess {
            vm.showToast(successMessage)
        }.onFailure {
            vm.showToast(errorMessage)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotifIfNeeded()
        handleIncomingIntent(intent)
        setContent {
            val settings by vm.settings.collectAsState()
            val isDark = resolveIsDark(settings.themeMode)

            LaunchedEffect(isDark) {
                if (isDark) {
                    val darkBg = DarkPodPalette.black.toArgb()
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(darkBg),
                        navigationBarStyle = SystemBarStyle.dark(darkBg),
                    )
                } else {
                    val lightBg = LightPodPalette.black.toArgb()
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(lightBg, lightBg),
                        navigationBarStyle = SystemBarStyle.light(lightBg, lightBg),
                    )
                }
            }

            KoanotoTheme(themeMode = settings.themeMode) {
                KoanotoRoot(
                    vm = vm,
                    onImportAudio = {
                        importAudioLauncher.launch(arrayOf("audio/*"))
                    },
                    onImportOpml = {
                        importOpmlLauncher.launch(arrayOf("text/xml", "application/xml", "text/x-opml", "*/*"))
                    },
                    onExportOpml = {
                        exportOpmlLauncher.launch("koanoto-subscriptions.opml")
                    },
                    onExportBackup = {
                        exportBackupLauncher.launch("koanoto-backup.json")
                    },
                    onImportBackup = {
                        importBackupLauncher.launch(arrayOf("application/json", "*/*"))
                    },
                    onExportDebugLog = {
                        exportLogLauncher.launch("koanoto-debug.log")
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.refreshFeedsIfStale()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        if (incoming == null) return
        when (incoming.action) {
            Intent.ACTION_SEND -> {
                val mime = incoming.type?.lowercase().orEmpty()
                val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    incoming.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    incoming.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null && (mime.startsWith("audio/") || LocalAudioImporter.isAudioFilename(streamUri.lastPathSegment))) {
                    vm.importLocalAudio(streamUri)
                }
            }
            Intent.ACTION_VIEW -> {
                val uri = incoming.data ?: return
                val scheme = uri.scheme?.lowercase().orEmpty()
                val mime = incoming.type?.lowercase()
                    ?: runCatching { contentResolver.getType(uri)?.lowercase() }.getOrNull()
                    ?: ""
                when (scheme) {
                    "podcast", "pcast", "itpc", "feed" -> {
                        val raw = uri.toString()
                        val httpUrl = "https://" + raw.substringAfter("://")
                        vm.selectTab(AppTab.DISCOVER)
                        vm.openDiscoverPreview(
                            DirectoryPodcast(
                                title = uri.host ?: "Podcast Feed",
                                author = "",
                                feedUrl = httpUrl,
                                artworkUrl = "",
                            )
                        )
                    }
                    "content", "file" -> {
                        if (mime.startsWith("audio/") || LocalAudioImporter.isAudioFilename(uri.lastPathSegment)) {
                            vm.importLocalAudio(uri)
                            return
                        }
                        runCatching {
                            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        }.onSuccess { text ->
                            if (!text.isNullOrBlank() && text.contains("<opml", ignoreCase = true)) {
                                vm.importOpml(text)
                            } else if (!text.isNullOrBlank()) {
                                vm.showToast("Unsupported file format")
                            }
                        }.onFailure {
                            vm.showToast("Could not open file")
                        }
                    }
                }
            }
        }
    }

    private fun requestNotifIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private val CapstanEaseOutCubic = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

private fun capstanRubber(p: Float): Float {
    if (p in 0f..1f) return p
    val over = if (p < 0f) -p else p - 1f
    val k = 0.55f
    val maxOver = 0.08f
    val shown = k * over / (1f + k * over / maxOver)
    return if (p < 0f) -shown else 1f + shown
}

@Composable
private fun KoanotoRoot(
    vm: PodcastViewModel,
    onImportAudio: () -> Unit,
    onImportOpml: () -> Unit,
    onExportOpml: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportDebugLog: () -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val activeTab by vm.activeTab.collectAsState()
    val playback by vm.playback.collectAsState()
    val playerExpanded by vm.playerExpanded.collectAsState()
    val settingsOpen by vm.settingsOpen.collectAsState()
    val toast by vm.toast.collectAsState()

    // Capstan 1:1 direct-manipulation sheet progress: 0f = expanded Now Playing, 1f = collapsed to mini-player
    val sheetProgress = remember { Animatable(if (playerExpanded) 0f else 1f) }
    var isDraggingSheet by remember { mutableStateOf(false) }
    var sheetDragOrigin by remember { mutableIntStateOf(0) }

    LaunchedEffect(playback.active) {
        if (!playback.active) {
            isDraggingSheet = false
            sheetProgress.snapTo(1f)
        }
    }

    LaunchedEffect(playerExpanded) {
        if (!isDraggingSheet) {
            val target = if (playerExpanded) 0f else 1f
            val dist = abs(target - sheetProgress.value).coerceIn(0f, 1f)
            if (dist > 0.001f) {
                val durMs = (180f + 70f * dist).toInt()
                sheetProgress.animateTo(target, tween(durMs, easing = CapstanEaseOutCubic))
            }
        }
    }

    val flickVelPx = with(density) { 680.dp.toPx() }
    fun settleSheet(velocityY: Float) {
        isDraggingSheet = false
        val p = sheetProgress.value
        val targetInt = when {
            velocityY >= flickVelPx -> 1
            velocityY <= -flickVelPx -> 0
            sheetDragOrigin == 0 -> if (p >= 0.33f) 1 else 0
            else -> if (p <= 0.67f) 0 else 1
        }
        val target = targetInt.toFloat()
        if (targetInt == 0) vm.expandPlayer() else vm.collapsePlayer()
        scope.launch {
            val dist = abs(target - sheetProgress.value).coerceIn(0f, 1f)
            val durMs = (180f + 70f * dist).toInt()
            sheetProgress.animateTo(target, tween(durMs, easing = CapstanEaseOutCubic))
        }
    }

    BackHandler(enabled = !playerExpanded && activeTab != AppTab.INBOX) {
        vm.selectTab(AppTab.INBOX)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PodColors.Black),
    ) {
        val screenHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // Layer 1: 4-tab app + Full-Width Mini-Player + Bottom Bar (hide chrome while soft keyboard is open)
        val isImeVisible = WindowInsets.ime.getBottom(density) > 0
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding(),
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Crossfade(
                    targetState = activeTab,
                    animationSpec = tween(160),
                    label = "tabFade",
                ) { tab ->
                    when (tab) {
                        AppTab.INBOX -> InboxScreen(vm)
                        AppTab.QUEUE -> QueueScreen(vm)
                        AppTab.SUBS -> LibraryScreen(vm)
                        AppTab.DISCOVER -> DiscoverScreen(vm, onRequestImportOpml = onImportOpml)
                    }
                }
            }

            if (!isImeVisible) {
                val settings by vm.settings.collectAsState()
                FloatingMiniPlayer(
                    playback = playback,
                    artworkPreference = settings.artworkPreference,
                    onExpand = { vm.expandPlayer() },
                    onTogglePlay = { vm.togglePlayPause() },
                    onPullUpStart = {
                        isDraggingSheet = true
                        sheetDragOrigin = 1
                        scope.launch { sheetProgress.stop() }
                    },
                    onPullUpDelta = { dyPx ->
                        scope.launch {
                            val next = (sheetProgress.value + dyPx / screenHeightPx).coerceIn(-0.12f, 1.05f)
                            sheetProgress.snapTo(next)
                        }
                    },
                    onPullUpEnd = { vy -> settleSheet(vy) },
                )

                BottomDockBar(
                    activeTab = activeTab,
                    onSelect = { vm.selectTab(it) },
                )
            }
        }

        // Layer 2: Full-Screen Capstan Direct-Manipulation Now Playing Sheet
        val sheetShown = capstanRubber(sheetProgress.value)
        val sheetDismiss = sheetShown.coerceIn(0f, 1f)
        val sheetVisible = playback.active && (sheetProgress.value < 0.998f || isDraggingSheet)

        BackHandler(enabled = playerExpanded) { vm.collapsePlayer() }
        if (sheetVisible) {
            val dimAlpha = 0.35f * (1f - sheetDismiss)
            if (dimAlpha > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = dimAlpha)),
                )
            }
            val scale = 1f - 0.04f * sheetDismiss
            val cornerDp = 24.dp * (sheetDismiss * 4f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = sheetShown * screenHeightPx
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        shape = RoundedCornerShape(cornerDp)
                        clip = sheetDismiss > 0.001f
                    },
            ) {
                NowPlayingSheet(
                    vm = vm,
                    onCollapse = { vm.collapsePlayer() },
                    onPullDownStart = {
                        isDraggingSheet = true
                        sheetDragOrigin = if (sheetProgress.value >= 0.5f) 1 else 0
                        scope.launch { sheetProgress.stop() }
                    },
                    onPullDownDelta = { dyPx ->
                        scope.launch {
                            val next = (sheetProgress.value + dyPx / screenHeightPx).coerceIn(-0.15f, 1.15f)
                            sheetProgress.snapTo(next)
                        }
                    },
                    onPullDownEnd = { vy -> settleSheet(vy) },
                )
            }
        }

        // Layer 3: Settings Sheet
        if (settingsOpen) {
            SettingsSheet(
                vm = vm,
                onDismiss = { vm.setSettingsOpen(false) },
                onImportAudio = onImportAudio,
                onImportOpml = onImportOpml,
                onExportOpml = onExportOpml,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
                onExportDebugLog = onExportDebugLog,
            )
        }

        // Layer 4: Quiet Gold-Bordered Toast Pill (with optional Undo action)
        AnimatedVisibility(
            visible = toast != null,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (playerExpanded) 30.dp else 94.dp),
        ) {
            toast?.let { msg ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(PodColors.SurfaceElev.copy(alpha = 0.96f))
                        .border(1.dp, PodColors.BorderGold, RoundedCornerShape(999.dp))
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(msg.text, style = PodType.cardSub.copy(color = PodColors.Ivory))
                    if (!msg.actionLabel.isNullOrBlank() && msg.onAction != null) {
                        Text(
                            text = msg.actionLabel,
                            style = PodType.label.copy(color = PodColors.GoldBright),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    msg.onAction.invoke()
                                    vm.dismissToast()
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}
