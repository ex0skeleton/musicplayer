package com.musicwiz.player.playback

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.musicwiz.player.data.DeleteResult
import com.musicwiz.player.data.LibraryRepository
import com.musicwiz.player.data.SettingsRepository
import com.musicwiz.player.model.PlaybackResumeState
import com.musicwiz.player.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class PlayerUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val isRestoredIdle: Boolean = false
)

data class PendingPermissionDelete(
    val track: Track,
    val intentSender: IntentSender?,
    val message: String
)

class PlaybackController(
    private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    private val trackRegistry = ConcurrentHashMap<String, Track>()

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _pendingPermissionDelete = MutableStateFlow<PendingPermissionDelete?>(null)
    val pendingPermissionDelete: StateFlow<PendingPermissionDelete?> = _pendingPermissionDelete.asStateFlow()

    private var pendingQueue: List<Track>? = null
    private var pendingIndex: Int = 0
    private var pendingStartPosMs: Long = 0L
    private var lastSavedTickMs: Long = 0L
    private var hasUserStoppedCard: Boolean = false

    init {
        connectController()
        startProgressLoop()
        observeResumeAndLikedState()
    }

    private fun observeResumeAndLikedState() {
        scope.launch {
            libraryRepository.resumeState.collectLatest { saved ->
                if (saved != null &&
                    !hasUserStoppedCard &&
                    _uiState.value.currentTrack == null &&
                    (mediaController?.mediaItemCount ?: 0) == 0 &&
                    saved.queue.isNotEmpty()
                ) {
                    val idx = saved.currentIndex.coerceIn(0, saved.queue.lastIndex)
                    val liked = libraryRepository.likedTrackIds.value
                    val hydratedQueue = saved.queue.map { it.copy(isLiked = it.id in liked) }
                    registerTracks(hydratedQueue)
                    val track = hydratedQueue[idx]
                    _uiState.value = PlayerUiState(
                        currentTrack = track,
                        queue = hydratedQueue,
                        currentIndex = idx,
                        isPlaying = false,
                        isBuffering = false,
                        positionMs = saved.positionMs.coerceAtLeast(0L),
                        durationMs = track.durationMs,
                        shuffleEnabled = saved.shuffleEnabled,
                        repeatMode = saved.repeatMode,
                        isRestoredIdle = true
                    )
                }
            }
        }

        scope.launch {
            libraryRepository.likedTrackIds.collectLatest { liked ->
                val cur = _uiState.value
                val updatedCurrent = cur.currentTrack?.let { it.copy(isLiked = it.id in liked) }
                val updatedQueue = cur.queue.map { it.copy(isLiked = it.id in liked) }
                if (updatedCurrent != cur.currentTrack || updatedQueue != cur.queue) {
                    _uiState.value = cur.copy(
                        currentTrack = updatedCurrent,
                        queue = updatedQueue
                    )
                }
            }
        }
    }

    private fun connectController() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
            mediaController = controller
            attachListener(controller)
            if (controller.mediaItemCount > 0) {
                syncStateFromController(controller)
            }

            pendingQueue?.let { q ->
                val idx = pendingIndex
                val pos = pendingStartPosMs
                pendingQueue = null
                pendingStartPosMs = 0L
                playTracksInternal(controller, q, idx, pos)
            }
        }, MoreExecutors.directExecutor())
    }

    private fun attachListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                syncStateFromController(controller)
            }
        })
    }

    private fun startProgressLoop() {
        scope.launch {
            while (isActive) {
                val c = mediaController
                if (c != null && c.isConnected && c.mediaItemCount > 0) {
                    val pos = c.currentPosition.coerceAtLeast(0L)
                    val dur = c.duration.takeIf { it > 0 } ?: _uiState.value.currentTrack?.durationMs ?: 0L
                    if (pos != _uiState.value.positionMs || dur != _uiState.value.durationMs) {
                        _uiState.value = _uiState.value.copy(positionMs = pos, durationMs = dur)
                    }
                    val now = System.currentTimeMillis()
                    if (c.isPlaying && now - lastSavedTickMs > 4000L) {
                        lastSavedTickMs = now
                        persistCurrentState()
                    }
                }
                delay(400L)
            }
        }
    }

    private fun syncStateFromController(controller: MediaController) {
        val count = controller.mediaItemCount
        if (count == 0) {
            // Do not overwrite restored idle state unless user explicitly stopped
            if (!_uiState.value.isRestoredIdle) {
                _uiState.value = PlayerUiState()
            }
            return
        }
        val liked = libraryRepository.likedTrackIds.value
        val queue = (0 until count).mapNotNull { idx ->
            val item = controller.getMediaItemAt(idx)
            findTrackById(item.mediaId)?.copy(isLiked = item.mediaId in liked)
        }
        val idx = controller.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val current = queue.getOrNull(idx)
        val dur = controller.duration.takeIf { it > 0 } ?: current?.durationMs ?: 0L
        _uiState.value = _uiState.value.copy(
            currentTrack = current,
            queue = queue,
            currentIndex = idx,
            isPlaying = controller.isPlaying || (controller.playWhenReady && controller.playbackState == Player.STATE_BUFFERING),
            isBuffering = controller.playbackState == Player.STATE_BUFFERING,
            positionMs = controller.currentPosition.coerceAtLeast(0L),
            durationMs = dur,
            shuffleEnabled = controller.shuffleModeEnabled,
            repeatMode = controller.repeatMode,
            isRestoredIdle = false
        )
        persistCurrentState()
    }

    private fun persistCurrentState() {
        val st = _uiState.value
        if (st.queue.isEmpty() || st.currentIndex !in st.queue.indices) return
        scope.launch {
            libraryRepository.savePlaybackResumeState(
                PlaybackResumeState(
                    queue = st.queue.take(150),
                    currentIndex = st.currentIndex,
                    positionMs = st.positionMs,
                    shuffleEnabled = st.shuffleEnabled,
                    repeatMode = st.repeatMode
                )
            )
        }
    }

    fun registerTracks(tracks: List<Track>) {
        tracks.forEach { trackRegistry[it.id] = it }
    }

    fun findTrackById(id: String): Track? {
        return trackRegistry[id]
            ?: libraryRepository.getAllUniqueTracks().firstOrNull { it.id == id }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0, startPositionMs: Long = 0L) {
        if (tracks.isEmpty()) return
        hasUserStoppedCard = false
        registerTracks(tracks)
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        val controller = mediaController
        if (controller == null || !controller.isConnected) {
            pendingQueue = tracks
            pendingIndex = safeIdx
            pendingStartPosMs = startPositionMs
            connectController()
            return
        }
        playTracksInternal(controller, tracks, safeIdx, startPositionMs)
    }

    private fun playTracksInternal(
        controller: MediaController,
        tracks: List<Track>,
        startIndex: Int,
        startPositionMs: Long = 0L
    ) {
        val items = tracks.map { it.toMediaItem() }
        controller.setMediaItems(items, startIndex, startPositionMs.coerceAtLeast(0L))
        controller.prepare()
        controller.play()
        syncStateFromController(controller)
    }

    private fun ensureRestoredQueuePlaying(overrideIndex: Int? = null, overridePositionMs: Long? = null): Boolean {
        val st = _uiState.value
        if (!st.isRestoredIdle || st.queue.isEmpty()) return false
        val idx = (overrideIndex ?: st.currentIndex).coerceIn(0, st.queue.lastIndex)
        val pos = overridePositionMs ?: st.positionMs
        val c = mediaController
        if (c != null && c.isConnected) {
            c.shuffleModeEnabled = st.shuffleEnabled
            c.repeatMode = st.repeatMode
            playTracksInternal(c, st.queue, idx, pos)
        } else {
            playTracks(st.queue, idx, pos)
        }
        return true
    }

    fun addToQueue(track: Track) {
        hasUserStoppedCard = false
        registerTracks(listOf(track))
        val controller = mediaController
        if (controller == null || !controller.isConnected || _uiState.value.isRestoredIdle) {
            playTracks(listOf(track), 0)
            return
        }
        if (controller.mediaItemCount == 0) {
            playTracks(listOf(track), 0)
        } else {
            controller.addMediaItem(track.toMediaItem())
            postMessage("Added \"${track.title}\" to queue")
            syncStateFromController(controller)
        }
    }

    fun playNext(track: Track) {
        hasUserStoppedCard = false
        registerTracks(listOf(track))
        val controller = mediaController
        if (controller == null || !controller.isConnected || controller.mediaItemCount == 0 || _uiState.value.isRestoredIdle) {
            playTracks(listOf(track), 0)
            return
        }
        val insertIndex = (controller.currentMediaItemIndex + 1).coerceAtMost(controller.mediaItemCount)
        controller.addMediaItem(insertIndex, track.toMediaItem())
        postMessage("Playing \"${track.title}\" next")
        syncStateFromController(controller)
    }

    fun togglePlayPause() {
        if (ensureRestoredQueuePlaying()) return
        val c = mediaController ?: return
        if (c.isPlaying || c.playWhenReady) {
            c.pause()
            persistCurrentState()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun skipNext() {
        val st = _uiState.value
        if (st.isRestoredIdle && st.queue.isNotEmpty()) {
            val nextIdx = if (st.currentIndex + 1 < st.queue.size) st.currentIndex + 1 else 0
            ensureRestoredQueuePlaying(overrideIndex = nextIdx, overridePositionMs = 0L)
            return
        }
        mediaController?.seekToNext()
    }

    fun skipPrevious() {
        val st = _uiState.value
        if (st.isRestoredIdle && st.queue.isNotEmpty()) {
            val prevIdx = if (st.currentIndex > 0) st.currentIndex - 1 else 0
            ensureRestoredQueuePlaying(overrideIndex = prevIdx, overridePositionMs = 0L)
            return
        }
        mediaController?.seekToPrevious()
    }

    fun seekTo(positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        if (_uiState.value.isRestoredIdle) {
            _uiState.value = _uiState.value.copy(positionMs = safePos)
            persistCurrentState()
            return
        }
        mediaController?.seekTo(safePos)
    }

    fun seekBy(deltaSec: Int) {
        val st = _uiState.value
        val target = (st.positionMs + deltaSec * 1000L).coerceAtLeast(0L)
        seekTo(target)
    }

    fun skipToQueueIndex(index: Int) {
        val st = _uiState.value
        if (st.isRestoredIdle) {
            ensureRestoredQueuePlaying(overrideIndex = index, overridePositionMs = 0L)
            return
        }
        val c = mediaController ?: return
        if (index in 0 until c.mediaItemCount) {
            c.seekTo(index, 0L)
            c.play()
        }
    }

    fun toggleShuffle() {
        val st = _uiState.value
        if (st.isRestoredIdle) {
            _uiState.value = st.copy(shuffleEnabled = !st.shuffleEnabled)
            persistCurrentState()
            return
        }
        val c = mediaController ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val st = _uiState.value
        val next = when (st.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        if (st.isRestoredIdle) {
            _uiState.value = st.copy(repeatMode = next)
            persistCurrentState()
            return
        }
        mediaController?.repeatMode = next
    }

    /**
     * Stops playback and hides the bottom play card when the user pulls it down.
     * Keeps the last played song metadata saved so reopening the app still reloads it.
     */
    fun stopAndHideMiniPlayer() {
        persistCurrentState()
        hasUserStoppedCard = true
        mediaController?.let { c ->
            c.stop()
            c.clearMediaItems()
        }
        runCatching {
            val intent = Intent(context, PlaybackService::class.java)
                .setAction(PlaybackService.ACTION_STOP_PLAYBACK)
            context.startService(intent)
        }
        _uiState.value = PlayerUiState()
    }

    fun deleteTrackFromUi(track: Track) {
        scope.launch {
            when (val res = libraryRepository.deleteTrackPermanently(track)) {
                is DeleteResult.Success -> {
                    removeTrackFromQueue(track.id)
                    onTrackDeletedFromPlayback(track)
                    postMessage("Permanently deleted: ${track.title}")
                }
                is DeleteResult.NeedsPermission -> {
                    requestForegroundDeletePermission(track, res.intentSender, res.message)
                }
                is DeleteResult.Error -> {
                    postMessage(res.message)
                }
            }
        }
    }

    private fun removeTrackFromQueue(trackId: String) {
        val st = _uiState.value
        if (st.isRestoredIdle) {
            val remaining = st.queue.filterNot { it.id == trackId }
            _uiState.value = if (remaining.isEmpty()) {
                PlayerUiState()
            } else {
                val idx = st.currentIndex.coerceIn(0, remaining.lastIndex)
                st.copy(queue = remaining, currentIndex = idx, currentTrack = remaining[idx])
            }
            return
        }
        val c = mediaController ?: return
        val idx = (0 until c.mediaItemCount).firstOrNull {
            c.getMediaItemAt(it).mediaId == trackId
        } ?: return
        c.removeMediaItem(idx)
    }

    fun onTrackDeletedFromPlayback(track: Track) {
        trackRegistry.remove(track.id)
        val c = mediaController
        if (c != null && c.mediaItemCount > 0) {
            syncStateFromController(c)
        } else {
            removeTrackFromQueue(track.id)
        }
    }

    fun requestForegroundDeletePermission(
        track: Track,
        intentSender: IntentSender?,
        message: String
    ) {
        _pendingPermissionDelete.value = PendingPermissionDelete(track, intentSender, message)
        postMessage(message)
    }

    fun clearPendingPermissionDelete(completedSuccessfully: Boolean) {
        val pending = _pendingPermissionDelete.value
        _pendingPermissionDelete.value = null
        if (completedSuccessfully && pending != null) {
            scope.launch {
                libraryRepository.refreshLocalLibrary()
                removeTrackFromQueue(pending.track.id)
                onTrackDeletedFromPlayback(pending.track)
                postMessage("Permanently deleted: ${pending.track.title}")
            }
        }
    }

    fun postMessage(message: String) {
        _messages.tryEmit(message)
    }

    private fun Track.toMediaItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUri?.let { Uri.parse(it) })
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setIsPlayable(true)
            .build()

        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(Uri.parse(mediaUri))
            .setMediaMetadata(metadata)
            .build()
    }
}
