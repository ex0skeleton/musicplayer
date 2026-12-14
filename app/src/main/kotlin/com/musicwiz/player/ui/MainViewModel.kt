package com.musicwiz.player.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musicwiz.player.MusicWizApplication
import com.musicwiz.player.data.NetworkStatus
import com.musicwiz.player.model.AlbumSummary
import com.musicwiz.player.model.AppSettings
import com.musicwiz.player.model.ArtistSummary
import com.musicwiz.player.model.FolderSummary
import com.musicwiz.player.model.MusicPlaylist
import com.musicwiz.player.model.SongSortOrder
import com.musicwiz.player.model.Track
import com.musicwiz.player.playback.PendingPermissionDelete
import com.musicwiz.player.playback.PlayerUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val isSearchingOnline: Boolean = false,
    val localMatches: List<Track> = emptyList(),
    val youtubeTracks: List<Track> = emptyList(),
    val youtubePlaylists: List<MusicPlaylist> = emptyList(),
    val error: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MusicWizApplication

    val settingsRepository = app.settingsRepository
    val libraryRepository = app.libraryRepository
    val localMediaScanner = app.localMediaScanner
    val youTubeExtractor = app.youTubeExtractor
    val playbackController = app.playbackController

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val localTracks: StateFlow<List<Track>> = libraryRepository.localTracks
    val playlists: StateFlow<List<MusicPlaylist>> = libraryRepository.playlists
    val likedTrackIds: StateFlow<Set<String>> = libraryRepository.likedTrackIds
    val recentHistory: StateFlow<List<Track>> = libraryRepository.recentHistory
    val searchHistory: StateFlow<List<String>> = libraryRepository.searchHistory
    val isScanning: StateFlow<Boolean> = libraryRepository.isScanning
    val playerState: StateFlow<PlayerUiState> = playbackController.uiState
    val pendingPermissionDelete: StateFlow<PendingPermissionDelete?> = playbackController.pendingPermissionDelete

    private val _sortOrder = MutableStateFlow(SongSortOrder.TITLE)
    val sortOrder: StateFlow<SongSortOrder> = _sortOrder.asStateFlow()

    val sortedAllSongs: StateFlow<List<Track>> = combine(
        localTracks,
        playlists,
        likedTrackIds,
        _sortOrder
    ) { local, pls, liked, sort ->
        val map = LinkedHashMap<String, Track>()
        local.forEach { map[it.id] = it.copy(isLiked = it.id in liked) }
        pls.flatMap { it.tracks }.forEach { t ->
            map.putIfAbsent(t.id, t.copy(isLiked = t.id in liked))
        }
        val list = map.values.toList()
        when (sort) {
            SongSortOrder.TITLE -> list.sortedBy { it.title.lowercase() }
            SongSortOrder.ARTIST -> list.sortedBy { it.artist.lowercase() }
            SongSortOrder.DATE_ADDED -> list.sortedByDescending { it.dateAddedSec }
            SongSortOrder.DURATION -> list.sortedByDescending { it.durationMs }
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val quickPicks: StateFlow<List<Track>> = combine(
        sortedAllSongs,
        likedTrackIds,
        libraryRepository.trackStats
    ) { songs, liked, _ ->
        libraryRepository.computeQuickPicks(songs, liked, limit = 12)
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val likedSongs: StateFlow<List<Track>> = combine(
        sortedAllSongs,
        likedTrackIds
    ) { songs, liked ->
        songs.filter { it.id in liked }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val artists: StateFlow<List<ArtistSummary>> = sortedAllSongs
        .combine(likedTrackIds) { songs, _ ->
            songs.groupBy { it.artist.ifBlank { "Unknown Artist" } }
                .map { (name, tracks) ->
                    ArtistSummary(
                        name = name,
                        songCount = tracks.size,
                        artworkUri = tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                        tracks = tracks
                    )
                }
                .sortedBy { it.name.lowercase() }
        }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val albums: StateFlow<List<AlbumSummary>> = sortedAllSongs
        .combine(likedTrackIds) { songs, _ ->
            songs.groupBy { it.album.ifBlank { "Singles & Other" } }
                .map { (name, tracks) ->
                    AlbumSummary(
                        name = name,
                        artist = tracks.firstOrNull()?.artist ?: "Unknown Artist",
                        songCount = tracks.size,
                        artworkUri = tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                        tracks = tracks
                    )
                }
                .sortedBy { it.name.lowercase() }
        }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val folders: StateFlow<List<FolderSummary>> = localTracks
        .combine(likedTrackIds) { songs, _ ->
            songs.groupBy { it.folderPath ?: "Music" }
                .map { (path, tracks) ->
                    FolderSummary(
                        path = path,
                        name = tracks.firstOrNull()?.folderName ?: path.substringAfterLast('/'),
                        songCount = tracks.size,
                        tracks = tracks
                    )
                }
                .sortedBy { it.name.lowercase() }
        }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _isImportingYoutube = MutableStateFlow(false)
    val isImportingYoutube: StateFlow<Boolean> = _isImportingYoutube.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _networkStatus = MutableStateFlow(youTubeExtractor.getNetworkStatus())
    val networkStatus: StateFlow<NetworkStatus> = _networkStatus.asStateFlow()

    private val _hasAudioPerm = MutableStateFlow(localMediaScanner.hasAudioReadPermission())
    val hasAudioPerm: StateFlow<Boolean> = _hasAudioPerm.asStateFlow()

    private val _hasSilentDeletePerm = MutableStateFlow(localMediaScanner.hasSilentDeletePermission())
    val hasSilentDeletePerm: StateFlow<Boolean> = _hasSilentDeletePerm.asStateFlow()

    fun refreshPermissionAndNetworkStatus() {
        _networkStatus.value = youTubeExtractor.getNetworkStatus()
        _hasAudioPerm.value = localMediaScanner.hasAudioReadPermission()
        _hasSilentDeletePerm.value = localMediaScanner.hasSilentDeletePermission()
    }

    fun refreshLocalLibrary() {
        refreshPermissionAndNetworkStatus()
        viewModelScope.launch {
            libraryRepository.refreshLocalLibrary()
        }
    }

    fun reloadLibraryAndPlaylists(showFeedback: Boolean = false) {
        refreshPermissionAndNetworkStatus()
        viewModelScope.launch {
            libraryRepository.reloadAllLibraryAndPlaylists(refreshYoutubeOnline = true)
            if (showFeedback) {
                playbackController.postMessage("Library & playlists reloaded")
            }
        }
    }

    fun setSortOrder(order: SongSortOrder) {
        _sortOrder.value = order
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        playbackController.playTracks(tracks, startIndex)
    }

    fun shufflePlay(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        playbackController.playTracks(shuffled, 0)
    }

    fun playNext(track: Track) = playbackController.playNext(track)
    fun addToQueue(track: Track) = playbackController.addToQueue(track)
    fun togglePlayPause() = playbackController.togglePlayPause()
    fun skipNext() = playbackController.skipNext()
    fun skipPrevious() = playbackController.skipPrevious()
    fun seekTo(ms: Long) = playbackController.seekTo(ms)
    fun seekBy(sec: Int) = playbackController.seekBy(sec)
    fun skipToQueueIndex(idx: Int) = playbackController.skipToQueueIndex(idx)
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()
    fun stopAndHideMiniPlayer() = playbackController.stopAndHideMiniPlayer()

    fun toggleLike(trackId: String) {
        viewModelScope.launch { libraryRepository.toggleLike(trackId) }
    }

    fun deleteTrackPermanently(track: Track) {
        playbackController.deleteTrackFromUi(track)
    }

    fun clearPendingPermissionDelete(success: Boolean) {
        playbackController.clearPendingPermissionDelete(success)
        refreshPermissionAndNetworkStatus()
    }

    fun importAndPlayYoutubePlaylist(
        urlOrId: String,
        autoPlay: Boolean = true,
        onComplete: (Result<MusicPlaylist>) -> Unit = {}
    ) {
        if (urlOrId.isBlank()) return
        refreshPermissionAndNetworkStatus()
        viewModelScope.launch {
            _isImportingYoutube.value = true
            val result = libraryRepository.importYoutubePlaylist(urlOrId)
            _isImportingYoutube.value = false
            result.onSuccess { pl ->
                if (autoPlay && pl.tracks.isNotEmpty()) {
                    playbackController.playTracks(pl.tracks, 0)
                }
                val actionWord = if (autoPlay) "Playing" else "Loaded"
                playbackController.postMessage("$actionWord \"${pl.name}\" (${pl.tracks.size} tracks)")
            }.onFailure { err ->
                playbackController.postMessage(err.message ?: "Failed to load YouTube playlist")
            }
            onComplete(result)
        }
    }

    fun createPlaylist(name: String, initialTracks: List<Track> = emptyList()) {
        viewModelScope.launch {
            val pl = libraryRepository.createLocalPlaylist(name, initialTracks)
            playbackController.postMessage("Created playlist \"${pl.name}\"")
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        viewModelScope.launch {
            libraryRepository.addTrackToPlaylist(playlistId, track)
            playbackController.postMessage("Added \"${track.title}\" to playlist")
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            libraryRepository.deletePlaylist(playlistId)
            playbackController.postMessage("Playlist removed")
        }
    }

    fun updateSearchQuery(query: String) {
        val local = if (query.isBlank()) {
            emptyList()
        } else {
            sortedAllSongs.value.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true) ||
                    it.album.contains(query, ignoreCase = true)
            }
        }
        _searchState.value = _searchState.value.copy(query = query, localMatches = local, error = null)
    }

    fun submitSearch(query: String = _searchState.value.query) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        refreshPermissionAndNetworkStatus()
        viewModelScope.launch {
            libraryRepository.recordSearch(trimmed)
            if (youTubeExtractor.extractPlaylistId(trimmed) != null) {
                _searchState.value = _searchState.value.copy(isSearchingOnline = true, error = null)
                val res = libraryRepository.importYoutubePlaylist(trimmed)
                _searchState.value = _searchState.value.copy(
                    isSearchingOnline = false,
                    youtubePlaylists = res.getOrNull()?.let { listOf(it) } ?: emptyList(),
                    youtubeTracks = res.getOrNull()?.tracks ?: emptyList(),
                    error = res.exceptionOrNull()?.message
                )
                return@launch
            }

            if (!youTubeExtractor.canStreamOnline(settings.value.streamOnMobileData)) {
                _searchState.value = _searchState.value.copy(
                    isSearchingOnline = false,
                    error = "Offline or mobile data streaming disabled. Showing local matches."
                )
                return@launch
            }

            _searchState.value = _searchState.value.copy(isSearchingOnline = true, error = null)
            val res = youTubeExtractor.searchYouTube(trimmed)
            res.onSuccess { (tracks, pls) ->
                _searchState.value = _searchState.value.copy(
                    isSearchingOnline = false,
                    youtubeTracks = tracks,
                    youtubePlaylists = pls,
                    error = null
                )
            }.onFailure { err ->
                _searchState.value = _searchState.value.copy(
                    isSearchingOnline = false,
                    error = err.message ?: "YouTube search failed"
                )
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings(transform)
        }
    }

    fun clearListenHistory() {
        viewModelScope.launch {
            libraryRepository.clearListenHistory()
            playbackController.postMessage("Listen history cleared")
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            libraryRepository.clearSearchHistory()
            playbackController.postMessage("Search history cleared")
        }
    }

    fun clearCaches() {
        viewModelScope.launch {
            libraryRepository.clearCaches()
            playbackController.postMessage("Song & stream cache cleared")
        }
    }

    suspend fun exportBackupJson(): String = libraryRepository.exportBackupJson()

    fun restoreBackupJson(raw: String) {
        viewModelScope.launch {
            libraryRepository.restoreBackupJson(raw)
                .onSuccess { playbackController.postMessage("Backup restored successfully") }
                .onFailure { playbackController.postMessage("Restore failed: ${it.message}") }
        }
    }
}
