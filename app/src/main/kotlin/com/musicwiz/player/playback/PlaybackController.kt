package com.musicwiz.player.playback

import android.content.ComponentName
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.musicwiz.player.data.DeleteResult
import com.musicwiz.player.data.LibraryRepository
import com.musicwiz.player.data.SettingsRepository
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
    val repeatMode: Int = Player.REPEAT_MODE_OFF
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

    init {
        connectController()
        startProgressLoop()
    }

    private fun connectController() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
            mediaController = controller
            attachListener(controller)
            syncStateFromController(controller)

            pendingQueue?.let { q ->
                val idx = pendingIndex
                pendingQueue = null
                playTracksInternal(controller, q, idx)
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
                }
                delay(400L)
            }
        }
    }

    private fun syncStateFromController(controller: MediaController) {
        val count = controller.mediaItemCount
        val queue = (0 until count).mapNotNull { idx ->
            val item = controller.getMediaItemAt(idx)
            findTrackById(item.mediaId)
        }
        val idx = controller.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val current = queue.getOrNull(idx)
        val dur = controller.duration.takeIf { it > 0 } ?: current?.durationMs ?: 0L
        _uiState.value = _uiState.value.copy(
            currentTrack = current,
            queue = queue,
            currentIndex = idx,
            isPlaying = controller.isPlaying || controller.playWhenReady && controller.playbackState == Player.STATE_BUFFERING,
            isBuffering = controller.playbackState == Player.STATE_BUFFERING,
            positionMs = controller.currentPosition.coerceAtLeast(0L),
            durationMs = dur,
            shuffleEnabled = controller.shuffleModeEnabled,
            repeatMode = controller.repeatMode
        )
    }

    fun registerTracks(tracks: List<Track>) {
        tracks.forEach { trackRegistry[it.id] = it }
    }

    fun findTrackById(id: String): Track? {
        return trackRegistry[id]
            ?: libraryRepository.getAllUniqueTracks().firstOrNull { it.id == id }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        registerTracks(tracks)
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        val controller = mediaController
        if (controller == null || !controller.isConnected) {
            pendingQueue = tracks
            pendingIndex = safeIdx
            connectController()
            return
        }
        playTracksInternal(controller, tracks, safeIdx)
    }

    private fun playTracksInternal(controller: MediaController, tracks: List<Track>, startIndex: Int) {
        val items = tracks.map { it.toMediaItem() }
        controller.setMediaItems(items, startIndex, 0L)
        controller.prepare()
        controller.play()
        syncStateFromController(controller)
    }

    fun addToQueue(track: Track) {
        registerTracks(listOf(track))
        val controller = mediaController
        if (controller == null || !controller.isConnected) {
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
        registerTracks(listOf(track))
        val controller = mediaController
        if (controller == null || !controller.isConnected || controller.mediaItemCount == 0) {
            playTracks(listOf(track), 0)
            return
        }
        val insertIndex = (controller.currentMediaItemIndex + 1).coerceAtMost(controller.mediaItemCount)
        controller.addMediaItem(insertIndex, track.toMediaItem())
        postMessage("Playing \"${track.title}\" next")
        syncStateFromController(controller)
    }

    fun togglePlayPause() {
        val c = mediaController ?: return
        if (c.isPlaying || c.playWhenReady) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun skipNext() {
        mediaController?.seekToNext()
    }

    fun skipPrevious() {
        mediaController?.seekToPrevious()
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun seekBy(deltaSec: Int) {
        val c = mediaController ?: return
        val target = (c.currentPosition + deltaSec * 1000L).coerceAtLeast(0L)
        c.seekTo(target)
    }

    fun skipToQueueIndex(index: Int) {
        val c = mediaController ?: return
        if (index in 0 until c.mediaItemCount) {
            c.seekTo(index, 0L)
            c.play()
        }
    }

    fun toggleShuffle() {
        val c = mediaController ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val c = mediaController ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun triggerNotificationDeletePrompt() {
        mediaController?.sendCustomCommand(
            SessionCommand(PlaybackService.ACTION_REQUEST_DELETE, Bundle.EMPTY),
            Bundle.EMPTY
        )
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
        val c = mediaController ?: return
        val idx = (0 until c.mediaItemCount).firstOrNull {
            c.getMediaItemAt(it).mediaId == trackId
        } ?: return
        c.removeMediaItem(idx)
    }

    fun onTrackDeletedFromPlayback(track: Track) {
        trackRegistry.remove(track.id)
        mediaController?.let { syncStateFromController(it) }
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
