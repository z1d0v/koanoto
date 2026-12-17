package com.koanoto.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.koanoto.app.BuildConfig
import com.koanoto.app.model.ArtworkPreference
import com.koanoto.app.model.ThemeMode
import com.koanoto.app.model.formatBytes
import com.koanoto.app.model.formatSpeed
import com.koanoto.app.model.nextSpeedStep
import com.koanoto.app.theme.PodColors
import com.koanoto.app.theme.PodType
import com.koanoto.app.ui.PodcastViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    vm: PodcastViewModel,
    onDismiss: () -> Unit,
    onImportAudio: () -> Unit,
    onImportOpml: () -> Unit,
    onExportOpml: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportDebugLog: () -> Unit,
) {
    val settings by vm.settings.collectAsState()
    val downloadedBytes by vm.downloadedBytes.collectAsState()
    val downloadedEpisodes by vm.downloadedEpisodes.collectAsState()
    var licensesOpen by remember { mutableStateOf(false) }
    var storageOpen by remember { mutableStateOf(false) }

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
                .fillMaxHeight(0.84f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Settings", style = PodType.kicker)
                Text("Koanoto", style = PodType.pageTitle.copy(fontSize = 24.sp))
            }

            // Appearance selector: System / Dark (OLED) / Light (Washi paper)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Appearance", style = PodType.kicker)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PodColors.SurfaceElev)
                        .border(1.dp, PodColors.Border, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val active = settings.themeMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) PodColors.Gold else PodColors.SurfaceElev)
                                .clickable { vm.updateSettings { it.copy(themeMode = mode) } }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = mode.label,
                                style = PodType.label.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) PodColors.OnGold else PodColors.Muted,
                                ),
                            )
                        }
                    }
                }
            }

            // Episode artwork selector: Episode art vs Podcast cover
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Episode artwork", style = PodType.kicker)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PodColors.SurfaceElev)
                        .border(1.dp, PodColors.Border, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ArtworkPreference.entries.forEach { pref ->
                        val active = settings.artworkPreference == pref
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) PodColors.Gold else PodColors.SurfaceElev)
                                .clickable { vm.updateSettings { it.copy(artworkPreference = pref) } }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = pref.label,
                                style = PodType.label.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) PodColors.OnGold else PodColors.Muted,
                                ),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = PodColors.Border, thickness = 0.75.dp)

            Text("Playback", style = PodType.kicker)

            SettingPillRow("Default speed", formatSpeed(settings.defaultSpeed)) {
                val next = nextSpeedStep(settings.defaultSpeed)
                vm.updateSettings { it.copy(defaultSpeed = next) }
            }

            SettingPillRow("Skip back interval", "-${settings.skipBackSec}s") {
                val next = when (settings.skipBackSec) { 10 -> 15; 15 -> 20; 20 -> 30; else -> 10 }
                vm.updateSettings { it.copy(skipBackSec = next) }
            }

            SettingPillRow("Skip forward interval", "+${settings.skipForwardSec}s") {
                val next = when (settings.skipForwardSec) { 15 -> 30; 30 -> 45; 45 -> 60; else -> 15 }
                vm.updateSettings { it.copy(skipForwardSec = next) }
            }

            SettingSwitchRow(
                title = "Smart pause rewind",
                subtitle = "Rewinds 2–10s automatically after long pauses",
                checked = settings.smartRewind,
                onChange = { v -> vm.updateSettings { it.copy(smartRewind = v) } },
            )

            SettingSwitchRow(
                title = "Volume leveling",
                subtitle = "Smooths quiet whispers and loud peaks for noisy rooms or driving",
                checked = settings.volumeLeveling,
                onChange = { v -> vm.updateSettings { it.copy(volumeLeveling = v) } },
            )

            HorizontalDivider(color = PodColors.Border, thickness = 0.75.dp)

            Text("Feeds & downloads", style = PodType.kicker)

            SettingSwitchRow(
                title = "Background feed refresh",
                subtitle = "Checks followed shows every 4 hours",
                checked = settings.backgroundRefresh,
                onChange = { v -> vm.updateSettings { it.copy(backgroundRefresh = v) } },
            )

            SettingSwitchRow(
                title = "Auto-download Saved on Wi-Fi",
                subtitle = "Downloads episodes you save when on unmetered Wi-Fi",
                checked = settings.autoDownloadSaved,
                onChange = { v -> vm.updateSettings { it.copy(autoDownloadSaved = v) } },
            )

            SettingSwitchRow(
                title = "Auto-delete played downloads",
                subtitle = "Removes local audio once an episode finishes",
                checked = settings.autoDeletePlayed,
                onChange = { v -> vm.updateSettings { it.copy(autoDeletePlayed = v) } },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Downloaded episodes", style = PodType.cardTitle)
                    Text("${downloadedEpisodes.size} files · ${formatBytes(downloadedBytes)}", style = PodType.monoGold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (downloadedEpisodes.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(PodColors.GoldWash)
                                .border(1.dp, PodColors.BorderGold, RoundedCornerShape(999.dp))
                                .clickable { storageOpen = true }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text("Manage", style = PodType.label.copy(color = PodColors.GoldBright, fontSize = 12.sp))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PodColors.DangerWash)
                            .border(1.dp, PodColors.Danger.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                            .clickable(enabled = downloadedEpisodes.isNotEmpty()) { vm.clearAllDownloads() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text("Clear all", style = PodType.label.copy(color = PodColors.Danger, fontSize = 12.sp))
                    }
                }
            }

            HorizontalDivider(color = PodColors.Border, thickness = 0.75.dp)

            Text("Local audio & backup", style = PodType.kicker)

            SettingsActionButton("Add audio file to Saved", Modifier.fillMaxWidth()) {
                onDismiss()
                onImportAudio()
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsActionButton("Import OPML", Modifier.weight(1f)) {
                    onDismiss()
                    onImportOpml()
                }
                SettingsActionButton("Export OPML", Modifier.weight(1f)) {
                    onDismiss()
                    onExportOpml()
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsActionButton("Backup JSON", Modifier.weight(1f)) {
                    onDismiss()
                    onExportBackup()
                }
                SettingsActionButton("Restore JSON", Modifier.weight(1f)) {
                    onDismiss()
                    onImportBackup()
                }
            }

            HorizontalDivider(color = PodColors.Border, thickness = 0.75.dp)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("About", style = PodType.kicker)
                Text(
                    "Koanoto · v${BuildConfig.VERSION_NAME}\nLocal-first Android podcast player · MIT License\nZero accounts, zero cloud sync, zero tracking.",
                    style = PodType.cardSub,
                )
                Text(
                    text = "Developed by z1d0v.",
                    style = PodType.cardSub.copy(fontSize = 13.sp, color = PodColors.Muted),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsActionButton("Licenses", Modifier.weight(1f)) { licensesOpen = true }
                    SettingsActionButton("Debug log", Modifier.weight(1f)) {
                        onDismiss()
                        onExportDebugLog()
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }

    if (storageOpen) {
        AlertDialog(
            onDismissRequest = { storageOpen = false },
            containerColor = PodColors.SurfaceElev,
            title = {
                Column {
                    Text("Manage Storage", style = PodType.cardTitle.copy(fontSize = 20.sp))
                    Text(
                        "${downloadedEpisodes.size} downloaded · ${formatBytes(downloadedBytes)}",
                        style = PodType.monoGold.copy(fontSize = 12.sp),
                    )
                }
            },
            text = {
                if (downloadedEpisodes.isEmpty()) {
                    Text("No downloaded episodes stored on this phone.", style = PodType.cardSub)
                } else {
                    Column(
                        modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        downloadedEpisodes.forEach { ep ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(PodColors.Surface)
                                    .border(0.75.dp, PodColors.Border, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text(
                                        text = ep.title,
                                        style = PodType.cardTitle.copy(fontSize = 14.sp),
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "${ep.showTitle} · ${formatBytes(ep.fileSizeBytes)}",
                                        style = PodType.mono.copy(fontSize = 12.sp),
                                        maxLines = 1,
                                    )
                                }
                                Text(
                                    text = "Delete",
                                    style = PodType.label.copy(color = PodColors.Danger, fontSize = 12.sp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(PodColors.DangerWash)
                                        .clickable { vm.toggleDownload(ep) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { storageOpen = false }) {
                    Text("Close", style = PodType.label.copy(color = PodColors.GoldBright))
                }
            },
        )
    }

    if (licensesOpen) {
        AlertDialog(
            onDismissRequest = { licensesOpen = false },
            containerColor = PodColors.SurfaceElev,
            title = { Text("Open-Source Licenses", style = PodType.cardTitle.copy(fontSize = 20.sp)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LicenseEntry("Koanoto", "MIT License · Copyright (c) 2026 z1d0v")
                    LicenseEntry("Kotlin & Coroutines", "Apache License 2.0 · JetBrains s.r.o.")
                    LicenseEntry("AndroidX, Jetpack Compose & Media3", "Apache License 2.0 · The Android Open Source Project")
                    LicenseEntry("OkHttp", "Apache License 2.0 · Square, Inc.")
                    LicenseEntry("Coil", "Apache License 2.0 · Coil Contributors")
                    LicenseEntry("Inter Typeface", "SIL Open Font License 1.1 · Rasmus Andersson")
                    LicenseEntry("JetBrains Mono Typeface", "SIL Open Font License 1.1 · JetBrains s.r.o.")
                }
            },
            confirmButton = {
                TextButton(onClick = { licensesOpen = false }) {
                    Text("Close", style = PodType.label.copy(color = PodColors.GoldBright))
                }
            },
        )
    }
}

@Composable
private fun LicenseEntry(name: String, details: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(name, style = PodType.cardTitle.copy(fontSize = 14.sp))
        Text(details, style = PodType.cardSub.copy(fontSize = 12.sp))
    }
}

@Composable
private fun SettingPillRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = PodType.cardTitle)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(PodColors.GoldWash)
                .border(1.dp, PodColors.BorderGold, RoundedCornerShape(999.dp))
                .clickable { onClick() }
                .padding(horizontal = 13.dp, vertical = 6.dp),
        ) {
            Text(value, style = PodType.monoGold.copy(fontSize = 12.sp))
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = PodType.cardTitle)
            Text(subtitle, style = PodType.cardSub.copy(fontSize = 14.sp))
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PodColors.OnGold,
                checkedTrackColor = PodColors.Gold,
                uncheckedThumbColor = PodColors.Muted,
                uncheckedTrackColor = PodColors.SurfaceElev,
            ),
        )
    }
}

@Composable
private fun SettingsActionButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(PodColors.SurfaceElev)
            .border(1.dp, PodColors.BorderGold, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = PodType.label.copy(color = PodColors.GoldBright, fontSize = 13.sp))
    }
}
