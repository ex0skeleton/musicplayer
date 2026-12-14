package com.musicwiz.player.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.musicwiz.player.MainActivity
import com.musicwiz.player.R
import com.musicwiz.player.MusicWizApplication
import com.musicwiz.player.data.DeleteResult
import com.musicwiz.player.data.YouTubeExtractorService
import com.musicwiz.player.model.AudioQualityOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var exoPlayer: ExoPlayer
    private lateinit var sessionPlayer: ConfirmDeleteForwardingPlayer
    private var mediaSession: MediaSession? = null

    private val cmdRequestDelete = SessionCommand(ACTION_REQUEST_DELETE, Bundle.EMPTY)
    private val cmdConfirmDelete = SessionCommand(ACTION_CONFIRM_DELETE, Bundle.EMPTY)
    private val cmdCancelDelete = SessionCommand(ACTION_CANCEL_DELETE, Bundle.EMPTY)

    private var pendingDeleteMediaId: String? = null
    private var pendingAutoCancelRunnable: Runnable? = null
    private var stopOnTaskClear: Boolean = false
    private var autoSkipOnError: Boolean = true
    private var deleteTimeoutSec: Int = 15

    @Volatile
    private var currentAudioQuality: AudioQualityOption = AudioQualityOption.AUTO

    @Volatile
    private var currentStreamOnMobileData: Boolean = true

    private val app: MusicWizApplication
        get() = application as MusicWizApplication

    override fun onCreate() {
        super.onCreate()
        ensurePlaybackChannel()

        val okHttpFactory = OkHttpDataSource.Factory(app.youTubeExtractor.okHttpClient)
        val defaultUpstream = DefaultDataSource.Factory(this, okHttpFactory)
        val resolvingFactory = ResolvingDataSource.Factory(defaultUpstream) { dataSpec ->
            val uriStr = dataSpec.uri.toString()
            val videoId = YouTubeExtractorService.parseVirtualVideoId(uriStr)
            if (videoId != null) {
                if (!app.youTubeExtractor.canStreamOnline(currentStreamOnMobileData)) {
                    throw java.io.IOException("Internet connection required (or mobile data streaming is disabled in Settings).")
                }
                val resolvedUrl = app.youTubeExtractor.resolveAudioStreamUrlBlocking(
                    videoId,
                    currentAudioQuality
                )
                dataSpec.withUri(Uri.parse(resolvedUrl))
            } else {
                dataSpec
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolvingFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        exoPlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (pendingDeleteMediaId != null && mediaItem?.mediaId != pendingDeleteMediaId) {
                    clearPendingDeleteState()
                }
                val item = mediaItem ?: return
                val track = app.playbackController.findTrackById(item.mediaId) ?: return
                serviceScope.launch {
                    app.libraryRepository.recordListen(track)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                app.playbackController.postMessage(
                    error.localizedMessage ?: "Playback error on current track"
                )
                if (autoSkipOnError && exoPlayer.hasNextMediaItem()) {
                    exoPlayer.seekToNextMediaItem()
                    exoPlayer.prepare()
                    exoPlayer.play()
                }
            }
        })

        sessionPlayer = ConfirmDeleteForwardingPlayer(exoPlayer)

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_PLAYER, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(openAppIntent)
            .setCallback(MusicWizSessionCallback())
            .setMediaButtonPreferences(buildNormalMediaButtons())
            .build()

        val defaultProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.notif_channel_playback)
            .build().apply {
                setSmallIcon(R.drawable.ic_notif_music)
            }

        setMediaNotificationProvider(object : MediaNotification.Provider {
            override fun createNotification(
                mediaSession: MediaSession,
                mediaButtonPreferences: ImmutableList<CommandButton>,
                actionFactory: MediaNotification.ActionFactory,
                onNotificationChangedCallback: MediaNotification.Provider.Callback
            ): MediaNotification {
                val created = defaultProvider.createNotification(
                    mediaSession,
                    mediaButtonPreferences,
                    actionFactory,
                    onNotificationChangedCallback
                )
                created.notification.visibility = Notification.VISIBILITY_PUBLIC
                return created
            }

            override fun handleCustomCommand(
                session: MediaSession,
                action: String,
                extras: Bundle
            ): Boolean {
                return defaultProvider.handleCustomCommand(session, action, extras)
            }
        })

        serviceScope.launch {
            app.settingsRepository.settingsFlow.collectLatest { settings ->
                stopOnTaskClear = settings.stopMusicOnTaskClear
                autoSkipOnError = settings.autoSkipOnError
                deleteTimeoutSec = settings.lockscreenDeleteConfirmTimeoutSec.coerceIn(5, 60)
                currentAudioQuality = settings.audioQuality
                currentStreamOnMobileData = settings.streamOnMobileData
                exoPlayer.skipSilenceEnabled = settings.skipSilence
            }
        }
    }

    private fun ensurePlaybackChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_playback),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_playback_desc)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNormalMediaButtons(): ImmutableList<CommandButton> {
        val deleteBtn = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_notif_delete)
            .setDisplayName("Delete")
            .setSessionCommand(cmdRequestDelete)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()
        return ImmutableList.of(deleteBtn)
    }

    private fun buildConfirmDeleteButtons(): ImmutableList<CommandButton> {
        val okBtn = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_notif_ok)
            .setDisplayName("OK")
            .setSessionCommand(cmdConfirmDelete)
            .setSlots(CommandButton.SLOT_BACK)
            .build()
        val cancelBtn = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_notif_cancel)
            .setDisplayName("Cancel")
            .setSessionCommand(cmdCancelDelete)
            .setSlots(CommandButton.SLOT_FORWARD)
            .build()
        return ImmutableList.of(okBtn, cancelBtn)
    }

    private fun enterPendingDeleteState() {
        val current = exoPlayer.currentMediaItem ?: return
        pendingDeleteMediaId = current.mediaId
        pendingAutoCancelRunnable?.let { mainHandler.removeCallbacks(it) }
        val autoCancel = Runnable { clearPendingDeleteState() }
        pendingAutoCancelRunnable = autoCancel
        mainHandler.postDelayed(autoCancel, deleteTimeoutSec * 1000L)

        mediaSession?.setMediaButtonPreferences(buildConfirmDeleteButtons())
        sessionPlayer.notifyDeletePromptChanged()
    }

    private fun clearPendingDeleteState() {
        if (pendingDeleteMediaId == null) return
        pendingDeleteMediaId = null
        pendingAutoCancelRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingAutoCancelRunnable = null

        mediaSession?.setMediaButtonPreferences(buildNormalMediaButtons())
        sessionPlayer.notifyDeletePromptChanged()
    }

    private fun executeConfirmedDelete() {
        val targetId = pendingDeleteMediaId ?: exoPlayer.currentMediaItem?.mediaId ?: return
        clearPendingDeleteState()

        val track = app.playbackController.findTrackById(targetId)
        if (track == null) {
            removeMediaItemById(targetId)
            return
        }

        serviceScope.launch {
            when (val res = app.libraryRepository.deleteTrackPermanently(track)) {
                is DeleteResult.Success -> {
                    removeMediaItemById(track.id)
                    app.playbackController.onTrackDeletedFromPlayback(track)
                    app.playbackController.postMessage("Permanently deleted: ${track.title}")
                }
                is DeleteResult.NeedsPermission -> {
                    app.playbackController.requestForegroundDeletePermission(track, res.intentSender, res.message)
                }
                is DeleteResult.Error -> {
                    app.playbackController.postMessage(res.message)
                }
            }
        }
    }

    private fun removeMediaItemById(mediaId: String) {
        val idx = (0 until exoPlayer.mediaItemCount).firstOrNull {
            exoPlayer.getMediaItemAt(it).mediaId == mediaId
        } ?: return

        val wasCurrent = exoPlayer.currentMediaItemIndex == idx
        val wasPlaying = exoPlayer.playWhenReady
        exoPlayer.removeMediaItem(idx)
        if (exoPlayer.mediaItemCount == 0) {
            exoPlayer.stop()
        } else if (wasCurrent && wasPlaying) {
            exoPlayer.prepare()
            exoPlayer.play()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (stopOnTaskClear || !exoPlayer.playWhenReady) {
            pauseAllPlayersAndStopSelf()
        }
    }

    override fun onDestroy() {
        pendingAutoCancelRunnable?.let { mainHandler.removeCallbacks(it) }
        mediaSession?.run {
            exoPlayer.release()
            release()
            mediaSession = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private inner class MusicWizSessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(cmdRequestDelete)
                .add(cmdConfirmDelete)
                .add(cmdCancelDelete)
                .build()

            val prefs = if (pendingDeleteMediaId != null) {
                buildConfirmDeleteButtons()
            } else {
                buildNormalMediaButtons()
            }

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setMediaButtonPreferences(prefs)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_REQUEST_DELETE -> {
                    enterPendingDeleteState()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_CONFIRM_DELETE -> {
                    executeConfirmedDelete()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_CANCEL_DELETE -> {
                    clearPendingDeleteState()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    private inner class ConfirmDeleteForwardingPlayer(player: Player) : ForwardingPlayer(player) {
        private val extraListeners = mutableSetOf<Player.Listener>()

        override fun addListener(listener: Player.Listener) {
            extraListeners.add(listener)
            super.addListener(listener)
        }

        override fun removeListener(listener: Player.Listener) {
            extraListeners.remove(listener)
            super.removeListener(listener)
        }

        override fun getAvailableCommands(): Player.Commands {
            val base = super.getAvailableCommands().buildUpon()
                .add(Player.COMMAND_PLAY_PAUSE)
            if (pendingDeleteMediaId != null) {
                base.remove(Player.COMMAND_SEEK_TO_PREVIOUS)
                base.remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                base.remove(Player.COMMAND_SEEK_TO_NEXT)
                base.remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            } else if (mediaItemCount > 0) {
                base.add(Player.COMMAND_SEEK_TO_PREVIOUS)
                base.add(Player.COMMAND_SEEK_TO_NEXT)
            }
            return base.build()
        }

        override fun isCommandAvailable(command: Int): Boolean {
            return availableCommands.contains(command)
        }

        override fun getCurrentMediaItem(): MediaItem? {
            val baseItem = super.getCurrentMediaItem() ?: return null
            if (pendingDeleteMediaId == null) return baseItem
            return baseItem.buildUpon()
                .setMediaMetadata(mediaMetadata)
                .build()
        }

        override fun getMediaMetadata(): MediaMetadata {
            val base = super.getMediaMetadata()
            val pendingId = pendingDeleteMediaId ?: return base
            val songTitle = base.title?.toString().orEmpty().ifBlank {
                app.playbackController.findTrackById(pendingId)?.title ?: "this song"
            }
            return base.buildUpon()
                .setTitle("Delete permanently?")
                .setDisplayTitle("Delete permanently?")
                .setArtist("OK to delete • Cancel to keep — $songTitle")
                .setSubtitle("OK to delete • Cancel to keep")
                .build()
        }

        override fun seekToPrevious() {
            if (super.hasPreviousMediaItem()) {
                super.seekToPrevious()
            } else if (super.mediaItemCount > 0) {
                super.seekTo(0L)
            }
        }

        override fun seekToNext() {
            if (super.hasNextMediaItem()) {
                super.seekToNext()
            } else if (super.mediaItemCount > 0) {
                super.seekTo(0, 0L)
            }
        }

        fun notifyDeletePromptChanged() {
            val metadata = mediaMetadata
            val commands = availableCommands
            extraListeners.toList().forEach { listener ->
                listener.onMediaMetadataChanged(metadata)
                listener.onAvailableCommandsChanged(commands)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "musicwiz_playback_channel"
        const val EXTRA_OPEN_PLAYER = "open_player_sheet"

        const val ACTION_REQUEST_DELETE = "com.musicwiz.player.action.REQUEST_DELETE"
        const val ACTION_CONFIRM_DELETE = "com.musicwiz.player.action.CONFIRM_DELETE"
        const val ACTION_CANCEL_DELETE = "com.musicwiz.player.action.CANCEL_DELETE"
    }
}
