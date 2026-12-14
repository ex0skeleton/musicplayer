package com.musicwiz.player.data

import android.content.Context
import com.musicwiz.player.model.LibraryBackupPayload
import com.musicwiz.player.model.MusicPlaylist
import com.musicwiz.player.model.PlaybackResumeState
import com.musicwiz.player.model.Track
import com.musicwiz.player.model.TrackSource
import com.musicwiz.player.model.TrackStats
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
    val searchHistory: List<String> = emptyList(),
    val trackStats: Map<String, TrackStats> = emptyMap(),
    val resumeState: PlaybackResumeState? = null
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

    private val _trackStats = MutableStateFlow<Map<String, TrackStats>>(emptyMap())
    val trackStats: StateFlow<Map<String, TrackStats>> = _trackStats.asStateFlow()

    private val _resumeState = MutableStateFlow<PlaybackResumeState?>(null)
    val resumeState: StateFlow<PlaybackResumeState?> = _resumeState.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    @Volatile
    private var initialized = false

    suspend fun initialize() {
        loadPersistedState()
        initialized = true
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
        _trackStats.value = parsed.trackStats
        _resumeState.value = parsed.resumeState
    }

    private suspend fun savePersistedState() = withContext(Dispatchers.IO) {
        val state = PersistedLibraryState(
            playlists = _playlists.value,
            likedTrackIds = _likedTrackIds.value.toList(),
            recentHistory = _recentHistory.value.take(60),
            searchHistory = _searchHistory.value.take(30),
            trackStats = _trackStats.value,
            resumeState = _resumeState.value
        )
        runCatching { libraryFile.writeText(json.encodeToString(state)) }
    }

    suspend fun refreshLocalLibrary() {
        _isScanning.value = true
        try {
            val settings = settingsRepository.getSettings()
            val scanned = localMediaScanner.scanLocalTracks(settings)
            val liked = _likedTrackIds.value
            val updatedLocal = scanned.map { it.copy(isLiked = it.id in liked) }
            _localTracks.value = updatedLocal
            syncPlaylistsWithLocalTracks(updatedLocal)
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun reloadAllLibraryAndPlaylists(refreshYoutubeOnline: Boolean = true) {
        refreshLocalLibrary()
        if (refreshYoutubeOnline) {
            val settings = settingsRepository.getSettings()
            if (youTubeExtractor.canStreamOnline(settings.streamOnMobileData)) {
                val ytPlaylists = _playlists.value.filter {
                    it.source == TrackSource.YOUTUBE && !it.youtubeUrl.isNullOrBlank()
                }
                for (pl in ytPlaylists) {
                    pl.youtubeUrl?.let { importYoutubePlaylist(it) }
                }
            }
        }
    }

    private suspend fun syncPlaylistsWithLocalTracks(scannedLocal: List<Track>) {
        if (!initialized) return
        val scannedById = scannedLocal.associateBy { it.id }
        val liked = _likedTrackIds.value
        var changed = false

        val updatedPlaylists = _playlists.value.map { pl ->
            val updatedTracks = pl.tracks.mapNotNull { t ->
                if (t.source == TrackSource.LOCAL) {
                    val refreshed = scannedById[t.id]
                    if (refreshed != null) {
                        refreshed.copy(isLiked = refreshed.id in liked)
                    } else if (t.localFilePath != null && !File(t.localFilePath).exists()) {
                        changed = true
                        null
                    } else {
                        t.copy(isLiked = t.id in liked)
                    }
                } else {
                    t.copy(isLiked = t.id in liked)
                }
            }
            if (updatedTracks != pl.tracks) {
                changed = true
                pl.copy(
                    tracks = updatedTracks,
                    artworkUri = updatedTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri ?: pl.artworkUri,
                    updatedAtMs = System.currentTimeMillis()
                )
            } else {
                pl
            }
        }

        if (changed) {
            _playlists.value = updatedPlaylists
            savePersistedState()
        }
    }

    suspend fun savePlaybackResumeState(state: PlaybackResumeState?) {
        _resumeState.value = state
        savePersistedState()
    }

    suspend fun importYoutubePlaylist(urlOrId: String): Result<MusicPlaylist> {
        val result = youTubeExtractor.fetchPlaylist(urlOrId)
        result.onSuccess { imported ->
            val liked = _likedTrackIds.value
            val tagged = imported.copy(
                tracks = imported.tracks.map { it.copy(isLiked = it.id in liked) }
            )
            val current = _playlists.value.toMutableList()
            val existingIdx = current.indexOfFirst {
                it.youtubePlaylistId != null && it.youtubePlaylistId == tagged.youtubePlaylistId
            }
            if (existingIdx >= 0) {
                current[existingIdx] = tagged
            } else {
                current.add(0, tagged)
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

    suspend fun toggleLike(trackId: String): Boolean {
        val next = _likedTrackIds.value.toMutableSet()
        val nowLiked = if (!next.add(trackId)) {
            next.remove(trackId)
            false
        } else {
            true
        }
        _likedTrackIds.value = next
        _localTracks.value = _localTracks.value.map { it.copy(isLiked = it.id in next) }
        _playlists.value = _playlists.value.map { pl ->
            pl.copy(tracks = pl.tracks.map { it.copy(isLiked = it.id in next) })
        }
        _recentHistory.value = _recentHistory.value.map { it.copy(isLiked = it.id in next) }
        savePersistedState()
        return nowLiked
    }

    suspend fun recordListen(track: Track) {
        val settings = settingsRepository.getSettings()
        if (settings.pauseListenHistory) return
        val updated = (listOf(track) + _recentHistory.value.filterNot { it.id == track.id }).take(60)
        _recentHistory.value = updated
        savePersistedState()
    }

    /**
     * Updates Quick Picks ranking criteria:
     * - Long plays (>= 15 seconds OR >= 40% of track duration) boost score
     * - Early skips (< 10 seconds before natural completion) penalize score
     */
    suspend fun recordListenEngagement(track: Track, listenedMs: Long, wasSkippedEarly: Boolean) {
        if (listenedMs <= 1_000L && !wasSkippedEarly) return
        val currentMap = _trackStats.value.toMutableMap()
        val prev = currentMap[track.id] ?: TrackStats(trackId = track.id)

        val isLongPlay = listenedMs >= 15_000L ||
            (track.durationMs > 0L && listenedMs >= (track.durationMs * 0.40).toLong())
        val isEarlySkip = wasSkippedEarly && listenedMs < 10_000L

        val updated = prev.copy(
            playCount = prev.playCount + 1,
            longPlayCount = prev.longPlayCount + if (isLongPlay) 1 else 0,
            skipCount = prev.skipCount + if (isEarlySkip) 1 else 0,
            totalListenMs = prev.totalListenMs + listenedMs.coerceAtLeast(0L),
            lastPlayedAtMs = System.currentTimeMillis()
        )
        currentMap[track.id] = updated
        _trackStats.value = currentMap
        savePersistedState()
    }

    fun computeQuickPicks(allSongs: List<Track>, likedIds: Set<String>, limit: Int = 12): List<Track> {
        if (allSongs.isEmpty()) return emptyList()
        val statsMap = _trackStats.value
        val now = System.currentTimeMillis()
        return allSongs
            .sortedByDescending { track ->
                val stats = statsMap[track.id]
                val likeScore = if (track.id in likedIds) 45L else 0L
                val longPlayScore = (stats?.longPlayCount ?: 0) * 16L
                val durationScore = ((stats?.totalListenMs ?: 0L) / 15_000L).coerceAtMost(20L) * 4L
                val skipPenalty = (stats?.skipCount ?: 0) * 12L
                val recencyBonus = if (stats != null && (now - stats.lastPlayedAtMs) < 86_400_000L) 6L else 0L
                likeScore + longPlayScore + durationScore + recencyBonus - skipPenalty
            }
            .take(limit)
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

    suspend fun deleteTrackPermanently(track: Track): DeleteResult {
        if (track.source == TrackSource.LOCAL) {
            val res = localMediaScanner.deleteLocalTrackPermanently(track)
            if (res !is DeleteResult.Success) return res
        }

        _localTracks.value = _localTracks.value.filterNot {
            it.id == track.id || (track.localFilePath != null && it.localFilePath == track.localFilePath)
        }
        _recentHistory.value = _recentHistory.value.filterNot { it.id == track.id }
        _likedTrackIds.value = _likedTrackIds.value - track.id
        _trackStats.value = _trackStats.value - track.id
        _playlists.value = _playlists.value.map { pl ->
            pl.copy(tracks = pl.tracks.filterNot { it.id == track.id })
        }
        _resumeState.value?.let { rs ->
            val filtered = rs.queue.filterNot { it.id == track.id }
            _resumeState.value = if (filtered.isEmpty()) null else rs.copy(
                queue = filtered,
                currentIndex = rs.currentIndex.coerceIn(0, filtered.lastIndex)
            )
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
        val liked = _likedTrackIds.value
        _localTracks.value.forEach { combined[it.id] = it.copy(isLiked = it.id in liked) }
        _playlists.value.flatMap { it.tracks }.forEach {
            combined.putIfAbsent(it.id, it.copy(isLiked = it.id in liked))
        }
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
