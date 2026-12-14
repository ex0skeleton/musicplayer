package com.musicwiz.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicwiz.player.R
import com.musicwiz.player.data.NetworkStatus
import com.musicwiz.player.model.AlbumSummary
import com.musicwiz.player.model.ArtistSummary
import com.musicwiz.player.model.FolderSummary
import com.musicwiz.player.model.LibraryFilter
import com.musicwiz.player.model.MusicPlaylist
import com.musicwiz.player.model.SongSortOrder
import com.musicwiz.player.model.Track
import com.musicwiz.player.model.TrackSource
import com.musicwiz.player.playback.PlayerUiState
import com.musicwiz.player.ui.components.TrackArtwork
import com.musicwiz.player.ui.components.TrackRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicWizMainTopBar(
    title: String,
    showLogo: Boolean = false,
    isReloading: Boolean = false,
    onSearchClick: () -> Unit,
    onReloadClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "reloadSpin")
    val spinAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "reloadAngle"
    )

    TopAppBar(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showLogo) {
                    Image(
                        painter = painterResource(id = R.drawable.musicwiz_logo),
                        contentDescription = "MusicWiz Logo",
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        actions = {
            IconButton(onClick = onSearchClick) {
                Icon(Icons.Rounded.Search, contentDescription = "Search")
            }
            IconButton(onClick = onReloadClick) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reload library and playlists",
                    modifier = if (isReloading) Modifier.rotate(spinAngle) else Modifier
                )
            }
            IconButton(onClick = onSettingsClick) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings")
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.94f)
        )
    )
}

@Composable
fun HomeScreen(
    allSongs: List<Track>,
    quickPicks: List<Track>,
    recentHistory: List<Track>,
    playlists: List<MusicPlaylist>,
    playerState: PlayerUiState,
    networkStatus: NetworkStatus,
    hasAudioPerm: Boolean,
    hasSilentDeletePerm: Boolean,
    isImportingYoutube: Boolean,
    contentPadding: PaddingValues,
    onRequestAudioPerm: () -> Unit,
    onRequestSilentDeletePerm: () -> Unit,
    onLoadYoutubePlaylist: (String) -> Unit,
    onPlayYoutubePlaylist: (String) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (String, Track) -> Unit,
    onToggleLike: (String) -> Unit,
    onRequestDelete: (Track) -> Unit
) {
    var ytDropdownExpanded by rememberSaveable { mutableStateOf(false) }
    var quickUrl by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    val chevronRotation by animateFloatAsState(
        targetValue = if (ytDropdownExpanded) 180f else 0f,
        animationSpec = tween(250, easing = FastOutSlowInEasing),
        label = "ytChevron"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!hasAudioPerm || !hasSilentDeletePerm) {
            item {
                ElevatedCard(
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.LockOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Setup Music & Lockscreen Delete",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (!hasAudioPerm) {
                            Text(
                                text = "Allow audio access so MusicWiz can scan and play your local songs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = onRequestAudioPerm) {
                                Text("Grant Audio Permission")
                            }
                        }
                        if (!hasSilentDeletePerm) {
                            Text(
                                text = "Enable All Files Access so tapping Delete -> OK on your lockscreen notification permanently deletes local songs without unlocking.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(onClick = onRequestSilentDeletePerm) {
                                Icon(Icons.Rounded.DeleteForever, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Enable Lockscreen Delete")
                            }
                        }
                    }
                }
            }
        }

        // Collapsible YouTube Playlist Player Dropdown Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        )
                    )
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                        RoundedCornerShape(22.dp)
                    )
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { ytDropdownExpanded = !ytDropdownExpanded }
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "YouTube Playlist Player",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (ytDropdownExpanded) "Paste a playlist link below" else "Tap to load or stream a YouTube playlist",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Wifi,
                                        null,
                                        modifier = Modifier.size(14.dp),
                                        tint = if (networkStatus == NetworkStatus.Offline) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                    Text(
                                        text = when (networkStatus) {
                                            NetworkStatus.Wifi -> "Wi-Fi"
                                            NetworkStatus.MobileData -> "Mobile Data"
                                            NetworkStatus.Offline -> "Offline"
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle YouTube Playlist options",
                                modifier = Modifier.rotate(chevronRotation)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = ytDropdownExpanded,
                        enter = expandVertically(
                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                        ) + fadeIn(tween(200)),
                        exit = shrinkVertically(
                            animationSpec = tween(220, easing = FastOutSlowInEasing)
                        ) + fadeOut(tween(150))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = quickUrl,
                                onValueChange = { quickUrl = it },
                                label = { Text("YouTube or YT Music Playlist URL / ID") },
                                placeholder = { Text("https://youtube.com/playlist?list=PL...") },
                                singleLine = true,
                                trailingIcon = {
                                    if (quickUrl.isNotEmpty()) {
                                        IconButton(onClick = { quickUrl = "" }) {
                                            Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AssistChip(
                                    onClick = {
                                        clipboard.getText()?.text?.let { pasted ->
                                            if (pasted.isNotBlank()) quickUrl = pasted.trim()
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(16.dp))
                                    },
                                    label = { Text("Paste Link") }
                                )
                                Text(
                                    text = "Supports YouTube & YT Music links",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (quickUrl.isNotBlank()) {
                                            onLoadYoutubePlaylist(quickUrl)
                                        }
                                    },
                                    enabled = !isImportingYoutube && quickUrl.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlaylistAdd, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Load Playlist")
                                }

                                Button(
                                    onClick = {
                                        if (quickUrl.isNotBlank()) {
                                            onPlayYoutubePlaylist(quickUrl)
                                            quickUrl = ""
                                        }
                                    },
                                    enabled = !isImportingYoutube && quickUrl.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isImportingYoutube) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Loading...")
                                    } else {
                                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Play Playlist")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (playlists.isNotEmpty()) {
            item {
                Text(
                    text = "Your Playlists",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        ElevatedCard(
                            modifier = Modifier
                                .width(156.dp)
                                .clickable { onOpenPlaylist(pl.id) },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                TrackArtwork(
                                    artworkUri = pl.artworkUri,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(128.dp),
                                    cornerRadius = 12.dp,
                                    iconSize = 36.dp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${pl.tracks.size} tracks • ${if (pl.source == TrackSource.YOUTUBE) "YouTube" else "Local"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Picks FIRST (longest played, non-skipped, favourited)
        if (quickPicks.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Quick Picks",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${allSongs.size} songs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            itemsIndexed(quickPicks, key = { _, t -> "qp_${t.id}" }) { idx, track ->
                TrackRow(
                    track = track,
                    isCurrent = playerState.currentTrack?.id == track.id,
                    isPlaying = playerState.isPlaying,
                    playlists = playlists,
                    onClick = { onPlayTracks(quickPicks, idx) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { plId -> onAddToPlaylist(plId, track) },
                    onToggleLike = { onToggleLike(track.id) },
                    onRequestDelete = { onRequestDelete(track) }
                )
            }
        } else {
            item {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.MusicNote,
                            null,
                            modifier = Modifier.size(44.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "No songs in library yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Add audio files to your phone or tap YouTube Playlist Player above to start listening.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Recently Played SECOND (swapped with Quick Picks)
        if (recentHistory.isNotEmpty()) {
            item {
                Text(
                    text = "Recently Played",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            itemsIndexed(recentHistory.take(8), key = { _, t -> "hist_${t.id}" }) { idx, track ->
                TrackRow(
                    track = track,
                    isCurrent = playerState.currentTrack?.id == track.id,
                    isPlaying = playerState.isPlaying,
                    playlists = playlists,
                    onClick = { onPlayTracks(recentHistory, idx) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { plId -> onAddToPlaylist(plId, track) },
                    onToggleLike = { onToggleLike(track.id) },
                    onRequestDelete = { onRequestDelete(track) }
                )
            }
        }
    }
}

@Composable
fun SongsScreen(
    songs: List<Track>,
    sortOrder: SongSortOrder,
    isScanning: Boolean,
    playerState: PlayerUiState,
    playlists: List<MusicPlaylist>,
    contentPadding: PaddingValues,
    onSortChange: (SongSortOrder) -> Unit,
    onRescan: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShufflePlay: (List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (String, Track) -> Unit,
    onToggleLike: (String) -> Unit,
    onRequestDelete: (Track) -> Unit
) {
    var sortMenuOpen by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onShufflePlay(songs) },
                        enabled = songs.isNotEmpty()
                    ) {
                        Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                    OutlinedButton(
                        onClick = { onPlayTracks(songs, 0) },
                        enabled = songs.isNotEmpty()
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play All")
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRescan) {
                        if (isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rescan")
                        }
                    }
                    Box {
                        TextButton(onClick = { sortMenuOpen = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(sortOrder.label)
                        }
                        DropdownMenu(
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false }
                        ) {
                            SongSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    onClick = {
                                        onSortChange(order)
                                        sortMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        itemsIndexed(songs, key = { _, t -> t.id }) { idx, track ->
            TrackRow(
                track = track,
                isCurrent = playerState.currentTrack?.id == track.id,
                isPlaying = playerState.isPlaying,
                playlists = playlists,
                onClick = { onPlayTracks(songs, idx) },
                onPlayNext = { onPlayNext(track) },
                onAddToQueue = { onAddToQueue(track) },
                onAddToPlaylist = { plId -> onAddToPlaylist(plId, track) },
                onToggleLike = { onToggleLike(track.id) },
                onRequestDelete = { onRequestDelete(track) }
            )
        }
    }
}

@Composable
fun FoldersScreen(
    folders: List<FolderSummary>,
    contentPadding: PaddingValues,
    onOpenFolder: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(folders, key = { it.path }) { folder ->
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenFolder(folder.path) },
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Folder,
                            null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(folder.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${folder.songCount} songs • ${folder.path}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ArtistsScreen(
    artists: List<ArtistSummary>,
    contentPadding: PaddingValues,
    onOpenArtist: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(artists, key = { it.name }) { artist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onOpenArtist(artist.name) }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackArtwork(
                    artworkUri = artist.artworkUri,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape),
                    cornerRadius = 27.dp
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(artist.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${artist.songCount} songs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun AlbumsScreen(
    albums: List<AlbumSummary>,
    contentPadding: PaddingValues,
    onOpenAlbum: (String) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(albums, key = { it.name }) { album ->
            ElevatedCard(
                modifier = Modifier.clickable { onOpenAlbum(album.name) },
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    TrackArtwork(
                        artworkUri = album.artworkUri,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(136.dp),
                        cornerRadius = 12.dp,
                        iconSize = 36.dp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = album.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${album.artist} • ${album.songCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun PlaylistsScreen(
    playlists: List<MusicPlaylist>,
    contentPadding: PaddingValues,
    onOpenPlaylist: (String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenYoutubeImportDialog: () -> Unit,
    onRefreshYoutubePlaylist: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenYoutubeImportDialog,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("YouTube Playlist")
                }
                OutlinedButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Local")
                }
            }
        }

        items(playlists, key = { it.id }) { pl ->
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPlaylist(pl.id) },
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrackArtwork(
                        artworkUri = pl.artworkUri,
                        modifier = Modifier.size(60.dp),
                        cornerRadius = 12.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pl.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${pl.tracks.size} tracks • ${if (pl.source == TrackSource.YOUTUBE) "YouTube" else "Local"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (pl.source == TrackSource.YOUTUBE && !pl.youtubeUrl.isNullOrBlank()) {
                        IconButton(onClick = { onRefreshYoutubePlaylist(pl.youtubeUrl) }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Sync YouTube Playlist")
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Playlist") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Playlist name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreatePlaylist(newName)
                        newName = ""
                        showCreateDialog = false
                    },
                    enabled = newName.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun LibraryScreen(
    allSongs: List<Track>,
    playlists: List<MusicPlaylist>,
    artists: List<ArtistSummary>,
    albums: List<AlbumSummary>,
    folders: List<FolderSummary>,
    likedCount: Int,
    historyCount: Int,
    playerState: PlayerUiState,
    contentPadding: PaddingValues,
    onOpenLikedSongs: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (String, Track) -> Unit,
    onToggleLike: (String) -> Unit,
    onRequestDelete: (Track) -> Unit
) {
    var activeFilter by remember { mutableStateOf(LibraryFilter.ALL) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibraryFilter.entries) { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text(filter.label) }
                    )
                }
            }
        }

        if (activeFilter == LibraryFilter.ALL) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ElevatedCard(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenLikedSongs),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Favorite, null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Liked Songs", style = MaterialTheme.typography.titleSmall)
                                Text("$likedCount tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    ElevatedCard(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenHistory),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("History", style = MaterialTheme.typography.titleSmall)
                                Text("$historyCount played", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        if (activeFilter == LibraryFilter.ALL || activeFilter == LibraryFilter.PLAYLISTS) {
            if (playlists.isNotEmpty()) {
                item { Text("Playlists", style = MaterialTheme.typography.titleMedium) }
                items(playlists, key = { "lib_pl_${it.id}" }) { pl ->
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPlaylist(pl.id) },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            TrackArtwork(pl.artworkUri, Modifier.size(48.dp), cornerRadius = 10.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(pl.name, style = MaterialTheme.typography.titleSmall)
                                Text("${pl.tracks.size} tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        if (activeFilter == LibraryFilter.ALL || activeFilter == LibraryFilter.FOLDERS) {
            if (folders.isNotEmpty()) {
                item { Text("Local Folders", style = MaterialTheme.typography.titleMedium) }
                items(folders, key = { "lib_f_${it.path}" }) { f ->
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenFolder(f.path) },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(f.name, style = MaterialTheme.typography.titleSmall)
                                Text("${f.songCount} songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        if (activeFilter == LibraryFilter.ARTISTS) {
            items(artists, key = { "lib_art_${it.name}" }) { a ->
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenArtist(a.name) },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Person, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(a.name, style = MaterialTheme.typography.titleSmall)
                            Text("${a.songCount} songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        if (activeFilter == LibraryFilter.ALBUMS) {
            items(albums, key = { "lib_alb_${it.name}" }) { al ->
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAlbum(al.name) },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        TrackArtwork(al.artworkUri, Modifier.size(48.dp), cornerRadius = 10.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(al.name, style = MaterialTheme.typography.titleSmall)
                            Text("${al.artist} • ${al.songCount} songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        if (activeFilter == LibraryFilter.ALL || activeFilter == LibraryFilter.SONGS) {
            if (allSongs.isNotEmpty()) {
                item { Text("Songs", style = MaterialTheme.typography.titleMedium) }
                itemsIndexed(allSongs, key = { _, t -> "lib_song_${t.id}" }) { idx, track ->
                    TrackRow(
                        track = track,
                        isCurrent = playerState.currentTrack?.id == track.id,
                        isPlaying = playerState.isPlaying,
                        playlists = playlists,
                        onClick = { onPlayTracks(allSongs, idx) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onAddToPlaylist = { plId -> onAddToPlaylist(plId, track) },
                        onToggleLike = { onToggleLike(track.id) },
                        onRequestDelete = { onRequestDelete(track) }
                    )
                }
            }
        }
    }
}
