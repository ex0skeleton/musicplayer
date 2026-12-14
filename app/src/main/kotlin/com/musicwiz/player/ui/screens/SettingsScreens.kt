package com.musicwiz.player.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Interests
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.musicwiz.player.BuildConfig
import com.musicwiz.player.R
import com.musicwiz.player.SettingsSection
import com.musicwiz.player.data.NetworkStatus
import com.musicwiz.player.model.AppSettings
import com.musicwiz.player.model.AudioQualityOption
import com.musicwiz.player.model.DarkModeOption
import com.musicwiz.player.model.LyricsPositionOption
import com.musicwiz.player.model.OuterTab
import com.musicwiz.player.model.PlayerBackgroundStyle
import com.musicwiz.player.model.ScannerSensitivityOption
import com.musicwiz.player.ui.components.GlassBackdrop
import com.musicwiz.player.ui.components.GlassCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHomeScreen(
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit
) {
    GlassBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Settings") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.72f)
                    )
                )
            }
        ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SettingsCardGroup {
                SettingsNavRow(
                    title = "Library and content",
                    subtitle = "YouTube streaming, sync mode, listen & search history",
                    icon = Icons.AutoMirrored.Rounded.LibraryBooks,
                    onClick = { onOpenSection(SettingsSection.LIBRARY_AND_CONTENT) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsNavRow(
                    title = "Local player settings",
                    subtitle = "Media scanner, folder filters, lockscreen file delete access",
                    icon = Icons.Rounded.SdCard,
                    onClick = { onOpenSection(SettingsSection.LOCAL_PLAYER) }
                )
            }

            SettingsCardGroup {
                SettingsNavRow(
                    title = "Appearance",
                    subtitle = "Theme mode, pure black, player backdrop",
                    icon = Icons.Rounded.Palette,
                    onClick = { onOpenSection(SettingsSection.APPEARANCE) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsNavRow(
                    title = "Interface",
                    subtitle = "Navigation tabs, default screen, swipe gestures, lyrics",
                    icon = Icons.Rounded.Interests,
                    onClick = { onOpenSection(SettingsSection.INTERFACE) }
                )
            }

            SettingsCardGroup {
                SettingsNavRow(
                    title = "Player and audio",
                    subtitle = "Audio quality, skip silence, seek steps, playback errors",
                    icon = Icons.Rounded.PlayArrow,
                    onClick = { onOpenSection(SettingsSection.PLAYER_AND_AUDIO) }
                )
            }

            SettingsCardGroup {
                SettingsNavRow(
                    title = "Backup and restore",
                    subtitle = "Export or restore playlists, history, and settings",
                    icon = Icons.Rounded.Restore,
                    onClick = { onOpenSection(SettingsSection.BACKUP_AND_RESTORE) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsNavRow(
                    title = "Storage",
                    subtitle = "Song cache limit and cache cleanup",
                    icon = Icons.Rounded.Storage,
                    onClick = { onOpenSection(SettingsSection.STORAGE) }
                )
            }

            SettingsCardGroup {
                SettingsNavRow(
                    title = "Experimental",
                    subtitle = "Lockscreen delete confirmation timer & diagnostics",
                    icon = Icons.Rounded.WarningAmber,
                    onClick = { onOpenSection(SettingsSection.EXPERIMENTAL) }
                )
            }

            SettingsCardGroup {
                SettingsNavRow(
                    title = "About",
                    subtitle = "MusicWiz ${BuildConfig.VERSION_NAME} • Free & Open Source",
                    icon = Icons.Rounded.Info,
                    onClick = { onOpenSection(SettingsSection.ABOUT) }
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDetailScreen(
    section: SettingsSection,
    settings: AppSettings,
    hasAudioPerm: Boolean,
    hasSilentDeletePerm: Boolean,
    cacheBytes: Long,
    networkStatus: NetworkStatus,
    onBack: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRequestAudioPerm: () -> Unit,
    onRequestSilentDeletePerm: () -> Unit,
    onRescanLocal: () -> Unit,
    onClearListenHistory: () -> Unit,
    onClearSearchHistory: () -> Unit,
    onClearCache: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    GlassBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(section.title) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.72f)
                    )
                )
            }
        ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (section) {
                SettingsSection.LIBRARY_AND_CONTENT -> {
                    SettingsCardGroup {
                        SwitchSettingRow(
                            title = "Stream YouTube on mobile data",
                            subtitle = "Play YouTube playlists over cellular data as well as Wi-Fi",
                            checked = settings.streamOnMobileData,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(streamOnMobileData = v) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Read-only YouTube playlist sync",
                            subtitle = "Keep imported YouTube playlists unmodified locally",
                            checked = settings.readOnlyYoutubeSync,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(readOnlyYoutubeSync = v) } }
                        )
                    }
                    SettingsCardGroup {
                        SwitchSettingRow(
                            title = "Pause listen history",
                            subtitle = "Stop recording recently played songs",
                            checked = settings.pauseListenHistory,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(pauseListenHistory = v) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ActionSettingRow(
                            title = "Clear listen history",
                            subtitle = "Remove all recently played items",
                            icon = Icons.Rounded.DeleteSweep,
                            onClick = onClearListenHistory
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Pause search history",
                            subtitle = "Do not save recent search queries",
                            checked = settings.pauseSearchHistory,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(pauseSearchHistory = v) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ActionSettingRow(
                            title = "Clear search history",
                            subtitle = "Erase saved search chips",
                            icon = Icons.Rounded.DeleteSweep,
                            onClick = onClearSearchHistory
                        )
                    }
                }

                SettingsSection.LOCAL_PLAYER -> {
                    SettingsCardGroup {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (hasSilentDeletePerm) Icons.Rounded.CheckCircle else Icons.Rounded.LockOpen,
                                    contentDescription = null,
                                    tint = if (hasSilentDeletePerm) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = if (hasSilentDeletePerm) {
                                        "Lockscreen Permanent Delete: Ready"
                                    } else {
                                        "Lockscreen Permanent Delete: Permission Needed"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "Android 11+ requires All Files Access to permanently delete shared local music files directly from the lockscreen notification without unlocking.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!hasSilentDeletePerm) {
                                Button(onClick = onRequestSilentDeletePerm) {
                                    Text("Grant All Files Access")
                                }
                            }
                            if (!hasAudioPerm) {
                                OutlinedButton(onClick = onRequestAudioPerm) {
                                    Text("Grant Audio Read Permission")
                                }
                            }
                        }
                    }

                    SettingsCardGroup {
                        ActionSettingRow(
                            title = "Scan local music now",
                            subtitle = "Refresh songs, artists, albums, and folders",
                            icon = Icons.Rounded.Refresh,
                            onClick = onRescanLocal
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ChoiceSettingRow(
                            title = "Scanner sensitivity",
                            currentValue = settings.scannerSensitivity.label,
                            options = ScannerSensitivityOption.entries.map { it to it.label },
                            selected = settings.scannerSensitivity,
                            onSelect = { opt -> onUpdateSettings { it.copy(scannerSensitivity = opt) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Strict audio extensions",
                            subtitle = "Only index MP3, FLAC, M4A, AAC, OGG, OPUS, WAV, ALAC",
                            checked = settings.strictFileExtensions,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(strictFileExtensions = v) } }
                        )
                    }

                    var newExcluded by remember { mutableStateOf("") }
                    SettingsCardGroup {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Excluded Folder Keywords", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = settings.excludedScanPaths.joinToString(", ").ifBlank { "None" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newExcluded,
                                    onValueChange = { newExcluded = it },
                                    placeholder = { Text("Folder name to exclude") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        val clean = newExcluded.trim()
                                        if (clean.isNotBlank()) {
                                            onUpdateSettings {
                                                it.copy(excludedScanPaths = (it.excludedScanPaths + clean).distinct())
                                            }
                                            newExcluded = ""
                                        }
                                    }
                                ) { Text("Add") }
                            }
                        }
                    }
                }

                SettingsSection.APPEARANCE -> {
                    SettingsCardGroup {
                        ChoiceSettingRow(
                            title = "Dark theme",
                            currentValue = settings.darkMode.label,
                            options = DarkModeOption.entries.map { it to it.label },
                            selected = settings.darkMode,
                            onSelect = { opt -> onUpdateSettings { it.copy(darkMode = opt) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Dynamic Material You colors",
                            subtitle = "Use wallpaper-derived accent colors instead of the default theme",
                            checked = settings.dynamicTheme,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(dynamicTheme = v) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Pure black (OLED)",
                            subtitle = "Use true #000000 pitch-black background in dark mode",
                            checked = settings.pureBlack,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(pureBlack = v) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "High contrast",
                            subtitle = "Increase text and border contrast",
                            checked = settings.highContrast,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(highContrast = v) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Slim navigation bar",
                            subtitle = "Hide text labels on bottom navigation bar",
                            checked = settings.slimNavBar,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(slimNavBar = v) } }
                        )
                    }

                    SettingsCardGroup {
                        ChoiceSettingRow(
                            title = "Player background style",
                            currentValue = settings.playerBackgroundStyle.label,
                            options = PlayerBackgroundStyle.entries.map { it to it.label },
                            selected = settings.playerBackgroundStyle,
                            onSelect = { opt -> onUpdateSettings { it.copy(playerBackgroundStyle = opt) } }
                        )
                    }
                }

                SettingsSection.INTERFACE -> {
                    val enabledTabs = OuterTab.decodeTabs(settings.enabledTabCodes)
                    SettingsCardGroup {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Navigation Tabs", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Choose and order navigation tabs shown in the bottom bar / rail.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            val orderedAll = (enabledTabs + OuterTab.entries.filterNot { it in enabledTabs })
                            orderedAll.forEach { tab ->
                                val isEnabled = tab in enabledTabs
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isEnabled,
                                        onCheckedChange = { checked ->
                                            val updated = if (checked) {
                                                enabledTabs + tab
                                            } else {
                                                if (enabledTabs.size > 1) enabledTabs - tab else enabledTabs
                                            }
                                            onUpdateSettings {
                                                it.copy(enabledTabCodes = OuterTab.encodeTabs(updated))
                                            }
                                        }
                                    )
                                    Icon(tab.icon, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(tab.label, modifier = Modifier.weight(1f))
                                    if (isEnabled) {
                                        val idx = enabledTabs.indexOf(tab)
                                        IconButton(
                                            enabled = idx > 0,
                                            onClick = {
                                                val list = enabledTabs.toMutableList()
                                                val tmp = list[idx - 1]
                                                list[idx - 1] = list[idx]
                                                list[idx] = tmp
                                                onUpdateSettings {
                                                    it.copy(enabledTabCodes = OuterTab.encodeTabs(list))
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                                        }
                                        IconButton(
                                            enabled = idx < enabledTabs.lastIndex,
                                            onClick = {
                                                val list = enabledTabs.toMutableList()
                                                val tmp = list[idx + 1]
                                                list[idx + 1] = list[idx]
                                                list[idx] = tmp
                                                onUpdateSettings {
                                                    it.copy(enabledTabCodes = OuterTab.encodeTabs(list))
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsCardGroup {
                        ChoiceSettingRow(
                            title = "Default open tab",
                            currentValue = enabledTabs.find { it.route == settings.defaultOpenTabRoute }?.label ?: "Home",
                            options = enabledTabs.map { it.route to it.label },
                            selected = settings.defaultOpenTabRoute,
                            onSelect = { route -> onUpdateSettings { it.copy(defaultOpenTabRoute = route) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Swipe to skip on mini-player",
                            subtitle = "Swipe left or right on the mini-player bar to change songs",
                            checked = settings.swipeToSkip,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(swipeToSkip = v) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Swipe to queue",
                            subtitle = "Quick swipe gestures add songs to queue",
                            checked = settings.swipeToQueue,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(swipeToQueue = v) } }
                        )
                    }

                    SettingsCardGroup {
                        ChoiceSettingRow(
                            title = "Lyrics alignment",
                            currentValue = settings.lyricsPosition.label,
                            options = LyricsPositionOption.entries.map { it to it.label },
                            selected = settings.lyricsPosition,
                            onSelect = { opt -> onUpdateSettings { it.copy(lyricsPosition = opt) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ChoiceSettingRow(
                            title = "Lyrics font size",
                            currentValue = "${settings.lyricsFontSizeSp} sp",
                            options = listOf(14, 16, 18, 20, 24, 28).map { it to "$it sp" },
                            selected = settings.lyricsFontSizeSp,
                            onSelect = { sz -> onUpdateSettings { it.copy(lyricsFontSizeSp = sz) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Multiline lyrics",
                            subtitle = "Wrap long lyrics across multiple lines",
                            checked = settings.lyricsMultiline,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(lyricsMultiline = v) } }
                        )
                    }
                }

                SettingsSection.PLAYER_AND_AUDIO -> {
                    SettingsCardGroup {
                        ChoiceSettingRow(
                            title = "Audio quality (YouTube streams)",
                            currentValue = settings.audioQuality.label,
                            options = AudioQualityOption.entries.map { it to it.label },
                            selected = settings.audioQuality,
                            onSelect = { q -> onUpdateSettings { it.copy(audioQuality = q) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ChoiceSettingRow(
                            title = "Seek increment",
                            currentValue = "${settings.seekIncrementSec}s",
                            options = listOf(5, 10, 15, 30).map { it to "$it seconds" },
                            selected = settings.seekIncrementSec,
                            onSelect = { sec -> onUpdateSettings { it.copy(seekIncrementSec = sec) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Skip silence",
                            subtitle = "Automatically skip silent gaps in audio tracks",
                            checked = settings.skipSilence,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(skipSilence = v) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Audio normalization",
                            subtitle = "Balance loudness across tracks",
                            checked = settings.audioNormalization,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(audioNormalization = v) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Auto-load more in queue",
                            subtitle = "Automatically continue playback across playlist tracks",
                            checked = settings.autoLoadMore,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(autoLoadMore = v) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Auto skip next on error",
                            subtitle = "Advance to next song if a stream fails to load",
                            checked = settings.autoSkipOnError,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(autoSkipOnError = v) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Stop music when app cleared",
                            subtitle = "Stop playback service if app is swiped from recents",
                            checked = settings.stopMusicOnTaskClear,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(stopMusicOnTaskClear = v) } }
                        )
                    }
                }

                SettingsSection.BACKUP_AND_RESTORE -> {
                    SettingsCardGroup {
                        ActionSettingRow(
                            title = "Backup library & settings",
                            subtitle = "Save playlists, liked songs, history, and settings as JSON",
                            icon = Icons.Rounded.Backup,
                            onClick = onExportBackup
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ActionSettingRow(
                            title = "Restore from backup",
                            subtitle = "Import a previously saved MusicWiz JSON backup",
                            icon = Icons.Rounded.UploadFile,
                            onClick = onImportBackup
                        )
                    }
                }

                SettingsSection.STORAGE -> {
                    val mbUsed = "%.2f MB".format(cacheBytes / (1024f * 1024f))
                    SettingsCardGroup {
                        ChoiceSettingRow(
                            title = "Max song cache size",
                            currentValue = when (settings.maxSongCacheMb) {
                                0 -> "Off"
                                -1 -> "Unlimited"
                                else -> "${settings.maxSongCacheMb} MB"
                            },
                            options = listOf(0 to "Off", 128 to "128 MB", 256 to "256 MB", 512 to "512 MB", 1024 to "1 GB", -1 to "Unlimited"),
                            selected = settings.maxSongCacheMb,
                            onSelect = { mb -> onUpdateSettings { it.copy(maxSongCacheMb = mb) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ActionSettingRow(
                            title = "Clear song & stream cache",
                            subtitle = "Currently using $mbUsed",
                            icon = Icons.Rounded.DeleteSweep,
                            onClick = onClearCache
                        )
                    }
                }

                SettingsSection.EXPERIMENTAL -> {
                    SettingsCardGroup {
                        ChoiceSettingRow(
                            title = "Lockscreen delete confirmation timeout",
                            currentValue = "${settings.lockscreenDeleteConfirmTimeoutSec} seconds",
                            options = listOf(10, 15, 30, 45).map { it to "$it seconds" },
                            selected = settings.lockscreenDeleteConfirmTimeoutSec,
                            onSelect = { sec -> onUpdateSettings { it.copy(lockscreenDeleteConfirmTimeoutSec = sec) } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Show network & extractor diagnostics",
                            subtitle = "Current network: $networkStatus",
                            checked = settings.showDebugDiagnostics,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(showDebugDiagnostics = v) } }
                        )
                    }
                }

                SettingsSection.ABOUT -> {
                    SettingsCardGroup {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.musicwiz_logo),
                                contentDescription = "MusicWiz Logo",
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(RoundedCornerShape(20.dp))
                            )
                            Text(
                                text = "MusicWiz",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Version ${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "MusicWiz is a free, open-source (GPL-3.0) Android music player built for effortless offline and online listening.\n\nUtilities & Highlights:\n• Local library playback organized by songs, folders, artists, albums, and playlists.\n• Stream YouTube and YouTube Music playlists over Wi-Fi or mobile data.\n• System media notification & lockscreen controls with Previous, Play/Pause, Next, Loop mode (Off / All / Single), and two-step OK/Cancel permanent file deletion right inside the card.\n• Smart Quick Picks ranked by listening duration and favourites, customizable navigation & audio preferences, and local JSON backup & restore with zero ads or tracking.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun SettingsCardGroup(content: @Composable ColumnScope.() -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        tintAlpha = 0.72f,
        content = content
    )
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(subtitle, maxLines = 2) },
        leadingContent = {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        trailingContent = {
            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    ListItem(
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(subtitle) },
        trailingContent = {
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable { onCheckedChange(!checked) }
    )
}

@Composable
private fun ActionSettingRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(subtitle) },
        leadingContent = {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun <T> ChoiceSettingRow(
    title: String,
    currentValue: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(currentValue, color = MaterialTheme.colorScheme.primary) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable { open = true }
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column {
                    options.forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelect(value)
                                    open = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = value == selected,
                                onClick = {
                                    onSelect(value)
                                    open = false
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text("Close") }
            }
        )
    }
}
