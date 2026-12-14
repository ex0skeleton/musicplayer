package com.musicwiz.player.data

import android.content.Context
import com.musicwiz.player.model.AppSettings
import com.musicwiz.player.model.LibraryBackupPayload
import com.musicwiz.player.model.MusicPlaylist
import com.musicwiz.player.model.Track
import com.musicwiz.player.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
private data class PersistedLibraryState(
    val playlists: List<MusicPlaylist> = emptyList(),
    val likedTrackIds: List<String> = emptyList(),
    val recentHistory: List<Track> = emptyList(),
    val searchHistory: List<String> = emptyList()
)

class LibraryRepository(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val localMediaScanner: LocalMediaScanner,
    private val youTubeExtractor: YouTubeExtractorService
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val libraryFile: File
        get() = File(context.filesDir, "musicwiz_library_v1.json")

    private val _localTracks = MutableStateFlow<List<Track>>(emptyList())
    val localTracks: StateFlow<List<Track>> = _localTracks.asStateFlow()

    private val _playlists = MutableStateFlow<List<MusicPlaylist>>(emptyList())
    val playlists: StateFlow<List<MusicPlaylist>> = _playlists.asStateFlow()

    private val _likedTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val likedTrackIds: StateFlow<Set<String>> = _likedTrackIds.asStateFlow()

    private val _recentHistory = MutableStateFlow<List<Track>>(emptyList())
    val recentHistory: StateFlow<List<Track>> = _recentHistory.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    suspend fun initialize() {
        loadPersistedState()
        refreshLocalLibrary()
    }

    private suspend fun loadPersistedState() = withContext(Dispatchers.IO) {
        if (!libraryFile.exists()) return@withContext
        val parsed = runCatching {
            json.decodeFromString<PersistedLibraryState>(libraryFile.readText())
        }.getOrNull() ?: return@withContext

        _playlists.value = parsed.playlists
        _likedTrackIds.value = parsed.likedTrackIds.toSet()
        _recentHistory.value = parsed.recentHistory
        _searchHistory.value = parsed.searchHistory
    }

    private suspend fun savePersistedState() = withContext(Dispatchers.IO) {
        val state = PersistedLibraryState(
            playlists = _playlists.value,
            likedTrackIds = _likedTrackIds.value.toList(),
            recentHistory = _recentHistory.value.take(60),
            searchHistory = _searchHistory.value.take(30)
        )
        runCatching { libraryFile.writeText(json.encodeToString(state)) }
    }

    suspend fun refreshLocalLibrary() {
        _isScanning.value = true
        try {
            val settings = settingsRepository.getSettings()
            val scanned = localMediaScanner.scanLocalTracks(settings)
            val liked = _likedTrackIds.value
            _localTracks.value = scanned.map { it.copy(isLiked = it.id in liked) }
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun importYoutubePlaylist(urlOrId: String): Result<MusicPlaylist> {
        val result = youTubeExtractor.fetchPlaylist(urlOrId)
        result.onSuccess { imported ->
            val current = _playlists.value.toMutableList()
            val existingIdx = current.indexOfFirst {
                it.youtubePlaylistId != null && it.youtubePlaylistId == imported.youtubePlaylistId
            }
            if (existingIdx >= 0) {
                current[existingIdx] = imported
            } else {
                current.add(0, imported)
            }
            _playlists.value = current
            savePersistedState()
        }
        return result
    }

    suspend fun createLocalPlaylist(name: String, initialTracks: List<Track> = emptyList()): MusicPlaylist {
        val created = MusicPlaylist(
            id = "local_pl_${UUID.randomUUID()}",
            name = name.trim().ifBlank { "New Playlist" },
            description = "${initialTracks.size} tracks",
            artworkUri = initialTracks.firstOrNull()?.artworkUri,
            source = TrackSource.LOCAL,
            tracks = initialTracks,
            updatedAtMs = System.currentTimeMillis()
        )
        _playlists.value = listOf(created) + _playlists.value
        savePersistedState()
        return created
    }

    suspend fun addTrackToPlaylist(playlistId: String, track: Track) {
        _playlists.value = _playlists.value.map { pl ->
            if (pl.id == playlistId && !pl.isReadOnlySync) {
                val dedup = if (pl.tracks.any { it.id == track.id }) pl.tracks else pl.tracks + track
                pl.copy(
                    tracks = dedup,
                    artworkUri = pl.artworkUri ?: track.artworkUri,
                    updatedAtMs = System.currentTimeMillis()
                )
            } else pl
        }
        savePersistedState()
    }

    suspend fun deletePlaylist(playlistId: String) {
        _playlists.value = _playlists.value.filterNot { it.id == playlistId }
        savePersistedState()
    }

    suspend fun toggleLike(trackId: String) {
        val next = _likedTrackIds.value.toMutableSet()
        if (!next.add(trackId)) next.remove(trackId)
        _likedTrackIds.value = next
        _localTracks.value = _localTracks.value.map { it.copy(isLiked = it.id in next) }
        savePersistedState()
    }

    suspend fun recordListen(track: Track) {
        val settings = settingsRepository.getSettings()
        if (settings.pauseListenHistory) return
        val updated = (listOf(track) + _recentHistory.value.filterNot { it.id == track.id }).take(60)
        _recentHistory.value = updated
        savePersistedState()
    }

    suspend fun clearListenHistory() {
        _recentHistory.value = emptyList()
        savePersistedState()
    }

    suspend fun recordSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        val settings = settingsRepository.getSettings()
        if (settings.pauseSearchHistory) return
        val updated = (listOf(trimmed) + _searchHistory.value.filterNot { it.equals(trimmed, true) }).take(25)
        _searchHistory.value = updated
        savePersistedState()
    }

    suspend fun clearSearchHistory() {
        _searchHistory.value = emptyList()
        savePersistedState()
    }

    /**
     * Permanently deletes a track:
     * - For local files: permanently removes file from device storage & MediaStore, then removes from all playlists & history.
     * - For YouTube / virtual playlist tracks: permanently removes from MusicWiz playlists & history.
     */
    suspend fun deleteTrackPermanently(track: Track): DeleteResult {
        if (track.source == TrackSource.LOCAL) {
            val res = localMediaScanner.deleteLocalTrackPermanently(track)
            if (res !is DeleteResult.Success) return res
        }

        _localTracks.value = _localTracks.value.filterNot { it.id == track.id || (track.localFilePath != null && it.localFilePath == track.localFilePath) }
        _recentHistory.value = _recentHistory.value.filterNot { it.id == track.id }
        _likedTrackIds.value = _likedTrackIds.value - track.id
        _playlists.value = _playlists.value.map { pl ->
            pl.copy(tracks = pl.tracks.filterNot { it.id == track.id })
        }
        savePersistedState()
        return DeleteResult.Success(track)
    }

    suspend fun exportBackupJson(): String {
        val payload = LibraryBackupPayload(
            settings = settingsRepository.getSettings(),
            playlists = _playlists.value,
            likedTrackIds = _likedTrackIds.value.toList(),
            recentHistory = _recentHistory.value,
            searchHistory = _searchHistory.value
        )
        return json.encodeToString(payload)
    }

    suspend fun restoreBackupJson(rawJson: String): Result<Unit> = runCatching {
        val payload = json.decodeFromString<LibraryBackupPayload>(rawJson)
        settingsRepository.replaceSettings(payload.settings)
        _playlists.value = payload.playlists
        _likedTrackIds.value = payload.likedTrackIds.toSet()
        _recentHistory.value = payload.recentHistory
        _searchHistory.value = payload.searchHistory
        savePersistedState()
        refreshLocalLibrary()
    }

    fun getAllUniqueTracks(): List<Track> {
        val combined = LinkedHashMap<String, Track>()
        _localTracks.value.forEach { combined[it.id] = it }
        _playlists.value.flatMap { it.tracks }.forEach { combined.putIfAbsent(it.id, it) }
        return combined.values.toList()
    }

    fun getCacheDirectorySizeBytes(): Long {
        val cacheRoot = context.cacheDir ?: return 0L
        return cacheRoot.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun clearCaches() = withContext(Dispatchers.IO) {
        youTubeExtractor.clearStreamCache()
        context.cacheDir?.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
    }
}
