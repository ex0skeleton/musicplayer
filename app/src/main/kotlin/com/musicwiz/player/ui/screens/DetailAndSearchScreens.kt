package com.musicwiz.player.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicwiz.player.model.MusicPlaylist
import com.musicwiz.player.model.Track
import com.musicwiz.player.playback.PlayerUiState
import com.musicwiz.player.ui.SearchUiState
import com.musicwiz.player.ui.components.GlassBackdrop
import com.musicwiz.player.ui.components.TrackArtwork
import com.musicwiz.player.ui.components.TrackRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    searchState: SearchUiState,
    searchHistory: List<String>,
    playlists: List<MusicPlaylist>,
    playerState: PlayerUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onImportYoutubePlaylist: (String) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (String, Track) -> Unit,
    onToggleLike: (String) -> Unit,
    onRequestDelete: (Track) -> Unit
) {
    GlassBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Search Music & YouTube") },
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
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchState.query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search songs, artists, or paste YT playlist link") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (searchState.query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch(searchState.query) }),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Button(
                    onClick = { onSubmitSearch(searchState.query) },
                    enabled = searchState.query.isNotBlank() && !searchState.isSearchingOnline,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (searchState.isSearchingOnline) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Searching YouTube...")
                    } else {
                        Text("Search Local & YouTube")
                    }
                }
            }

            if (searchState.query.isBlank() && searchHistory.isNotEmpty()) {
                item {
                    Text("Recent Searches", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(searchHistory) { item ->
                            AssistChip(
                                onClick = {
                                    onQueryChange(item)
                                    onSubmitSearch(item)
                                },
                                label = { Text(item) }
                            )
                        }
                    }
                }
            }

            if (!searchState.error.isNullOrBlank()) {
                item {
                    Text(
                        text = searchState.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (searchState.localMatches.isNotEmpty()) {
                item { Text("Local Matches", style = MaterialTheme.typography.titleMedium) }
                itemsIndexed(searchState.localMatches, key = { _, t -> "sr_loc_${t.id}" }) { idx, track ->
                    TrackRow(
                        track = track,
                        isCurrent = playerState.currentTrack?.id == track.id,
                        isPlaying = playerState.isPlaying,
                        playlists = playlists,
                        onClick = { onPlayTracks(searchState.localMatches, idx) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onAddToPlaylist = { plId -> onAddToPlaylist(plId, track) },
                        onToggleLike = { onToggleLike(track.id) },
                        onRequestDelete = { onRequestDelete(track) }
                    )
                }
            }

            if (searchState.youtubePlaylists.isNotEmpty()) {
                item { Text("YouTube Playlists", style = MaterialTheme.typography.titleMedium) }
                items(searchState.youtubePlaylists, key = { "sr_ytpl_${it.id}" }) { pl ->
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pl.youtubeUrl?.let(onImportYoutubePlaylist) },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(pl.artworkUri, Modifier.size(52.dp), cornerRadius = 10.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pl.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(pl.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            TextButton(onClick = { pl.youtubeUrl?.let(onImportYoutubePlaylist) }) {
                                Text("Play")
                            }
                        }
                    }
                }
            }

            if (searchState.youtubeTracks.isNotEmpty()) {
                item { Text("YouTube Tracks", style = MaterialTheme.typography.titleMedium) }
                itemsIndexed(searchState.youtubeTracks, key = { _, t -> "sr_yt_${t.id}" }) { idx, track ->
                    TrackRow(
                        track = track,
                        isCurrent = playerState.currentTrack?.id == track.id,
                        isPlaying = playerState.isPlaying,
                        playlists = playlists,
                        onClick = { onPlayTracks(searchState.youtubeTracks, idx) },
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackCollectionDetailScreen(
    title: String,
    subtitle: String,
    artworkUri: String?,
    tracks: List<Track>,
    playlists: List<MusicPlaylist>,
    playerState: PlayerUiState,
    showRefreshYoutube: Boolean = false,
    showDeletePlaylist: Boolean = false,
    onBack: () -> Unit,
    onRefreshYoutube: () -> Unit = {},
    onDeletePlaylist: () -> Unit = {},
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShufflePlay: (List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (String, Track) -> Unit,
    onToggleLike: (String) -> Unit,
    onRequestDelete: (Track) -> Unit
) {
    GlassBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (showRefreshYoutube) {
                            IconButton(onClick = onRefreshYoutube) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Sync Playlist")
                            }
                        }
                        if (showDeletePlaylist) {
                            IconButton(onClick = onDeletePlaylist) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove Playlist")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.72f)
                    )
                )
            }
        ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 90.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    TrackArtwork(
                        artworkUri = artworkUri,
                        modifier = Modifier.size(96.dp),
                        cornerRadius = 18.dp,
                        iconSize = 38.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onPlayTracks(tracks, 0) },
                        enabled = tracks.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Play All")
                    }
                    OutlinedButton(
                        onClick = { onShufflePlay(tracks) },
                        enabled = tracks.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            itemsIndexed(tracks, key = { idx, t -> "${t.id}_$idx" }) { idx, track ->
                TrackRow(
                    track = track,
                    isCurrent = playerState.currentTrack?.id == track.id,
                    isPlaying = playerState.isPlaying,
                    playlists = playlists,
                    onClick = { onPlayTracks(tracks, idx) },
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
