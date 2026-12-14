package com.musicwiz.player.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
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
import com.musicwiz.player.MusicWizApplication
import com.musicwiz.player.R
import com.musicwiz.player.data.DeleteResult
import com.musicwiz.player.data.YouTubeExtractorService
import com.musicwiz.player.model.AudioQualityOption
import com.musicwiz.player.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private enum class NotificationDeleteStage {
        NONE,
        CONFIRM_DELETE,
        NEED_PERMISSION
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var exoPlayer: ExoPlayer
    private lateinit var sessionPlayer: MusicWizSessionPlayer
    private var mediaSession: MediaSession? = null

    private val cmdCycleRepeat = SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY)
    private val cmdToggleShuffle = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
    private val cmdRequestDelete = SessionCommand(ACTION_REQUEST_DELETE, Bundle.EMPTY)
    private val cmdConfirmDelete = SessionCommand(ACTION_CONFIRM_DELETE, Bundle.EMPTY)
    private val cmdCancelDelete = SessionCommand(ACTION_CANCEL_DELETE, Bundle.EMPTY)
    private val cmdOpenPermission = SessionCommand(ACTION_OPEN_DELETE_PERMISSION, Bundle.EMPTY)

    private var deleteStage: NotificationDeleteStage = NotificationDeleteStage.NONE
    private var pendingDeleteMediaId: String? = null
    private var pendingAutoCancelRunnable: Runnable? = null

    private var currentTrackRef: Track? = null
    private var currentTrackStartedWallMs: Long = 0L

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
                flushTrackEngagement(
                    wasSkipped = reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
                )

                if (deleteStage != NotificationDeleteStage.NONE && mediaItem?.mediaId != pendingDeleteMediaId) {
                    clearPendingDeleteState()
                }

                val item = mediaItem ?: run {
                    currentTrackRef = null
                    return
                }
                val track = app.playbackController.findTrackById(item.mediaId)
                currentTrackRef = track
                currentTrackStartedWallMs = System.currentTimeMillis()
                if (track != null) {
                    serviceScope.launch { app.libraryRepository.recordListen(track) }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    flushTrackEngagement(wasSkipped = false)
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (deleteStage == NotificationDeleteStage.NONE) {
                    mediaSession?.setMediaButtonPreferences(buildNormalMediaButtons())
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                if (deleteStage == NotificationDeleteStage.NONE) {
                    mediaSession?.setMediaButtonPreferences(buildNormalMediaButtons())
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

        sessionPlayer = MusicWizSessionPlayer(exoPlayer)

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(openAppPendingIntent())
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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_PLAYBACK) {
            flushTrackEngagement(wasSkipped = false)
            clearPendingDeleteState()
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun flushTrackEngagement(wasSkipped: Boolean) {
        val prevTrack = currentTrackRef ?: return
        val started = currentTrackStartedWallMs
        if (started <= 0L) return
        val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(0L)
        currentTrackStartedWallMs = 0L
        serviceScope.launch {
            app.libraryRepository.recordListenEngagement(
                track = prevTrack,
                listenedMs = elapsed,
                wasSkippedEarly = wasSkipped
            )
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

    private fun openAppPendingIntent(): PendingIntent {
        return PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_PLAYER, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun permissionActivityPendingIntent(): PendingIntent {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(
            this,
            901,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildNormalMediaButtons(): ImmutableList<CommandButton> {
        // Android 13+ SystemUI Media Carousel shows Prev (slot 2), Play/Pause (slot 1), Next (slot 3),
        // plus 2 overflow buttons (slot 4 & slot 5). Placing Loop mode immediately left of Delete ensures
        // both Loop (Off/All/Single) and Delete are always visible in the SystemUI card, with Shuffle also
        // exposed for legacy/full controllers.
        val (loopIconRes, loopName) = when (exoPlayer.repeatMode) {
            Player.REPEAT_MODE_ALL -> R.drawable.ic_notif_repeat_all to "Loop: All"
            Player.REPEAT_MODE_ONE -> R.drawable.ic_notif_repeat_one to "Loop: Single"
            else -> R.drawable.ic_notif_repeat_off to "Loop: Off"
        }
        val loopBtn = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(loopIconRes)
            .setDisplayName(loopName)
            .setSessionCommand(cmdCycleRepeat)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        val deleteBtn = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_notif_delete)
            .setDisplayName("Delete")
            .setSessionCommand(cmdRequestDelete)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        val shuffleBtn = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_notif_shuffle)
            .setDisplayName(if (exoPlayer.shuffleModeEnabled) "Shuffle: On" else "Shuffle: Off")
            .setSessionCommand(cmdToggleShuffle)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        return ImmutableList.of(loopBtn, deleteBtn, shuffleBtn)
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

    private fun buildPermissionPromptButtons(): ImmutableList<CommandButton> {
        val allowBtn = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_notif_ok)
            .setDisplayName("Grant Access")
            .setSessionCommand(cmdOpenPermission)
            .setSlots(CommandButton.SLOT_BACK)
            .build()
        val cancelBtn = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_notif_cancel)
            .setDisplayName("Cancel")
            .setSessionCommand(cmdCancelDelete)
            .setSlots(CommandButton.SLOT_FORWARD)
            .build()
        return ImmutableList.of(allowBtn, cancelBtn)
    }

    private fun enterPendingDeleteState() {
        val current = exoPlayer.currentMediaItem ?: return
        pendingDeleteMediaId = current.mediaId
        deleteStage = NotificationDeleteStage.CONFIRM_DELETE
        scheduleDeleteAutoCancel()

        mediaSession?.setSessionActivity(openAppPendingIntent())
        mediaSession?.setMediaButtonPreferences(buildConfirmDeleteButtons())
        sessionPlayer.notifyDeletePromptChanged()
    }

    private fun enterPermissionPromptState() {
        deleteStage = NotificationDeleteStage.NEED_PERMISSION
        scheduleDeleteAutoCancel()

        // Tapping either the checkmark button OR the card opens Android's permission screen directly
        // without opening any prompt inside the app (if locked, Android asks to unlock first).
        mediaSession?.setSessionActivity(permissionActivityPendingIntent())
        mediaSession?.setMediaButtonPreferences(buildPermissionPromptButtons())
        sessionPlayer.notifyDeletePromptChanged()
    }

    private fun scheduleDeleteAutoCancel() {
        pendingAutoCancelRunnable?.let { mainHandler.removeCallbacks(it) }
        val autoCancel = Runnable { clearPendingDeleteState() }
        pendingAutoCancelRunnable = autoCancel
        mainHandler.postDelayed(autoCancel, deleteTimeoutSec * 1000L)
    }

    private fun clearPendingDeleteState() {
        if (deleteStage == NotificationDeleteStage.NONE && pendingDeleteMediaId == null) return
        deleteStage = NotificationDeleteStage.NONE
        pendingDeleteMediaId = null
        pendingAutoCancelRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingAutoCancelRunnable = null

        mediaSession?.setSessionActivity(openAppPendingIntent())
        mediaSession?.setMediaButtonPreferences(buildNormalMediaButtons())
        sessionPlayer.notifyDeletePromptChanged()
    }

    private fun executeConfirmedDelete() {
        val targetId = pendingDeleteMediaId ?: exoPlayer.currentMediaItem?.mediaId ?: return
        val track = app.playbackController.findTrackById(targetId)
        if (track == null) {
            clearPendingDeleteState()
            removeMediaItemById(targetId)
            return
        }

        serviceScope.launch {
            when (app.libraryRepository.deleteTrackPermanently(track)) {
                is DeleteResult.Success -> {
                    clearPendingDeleteState()
                    removeMediaItemById(track.id)
                    app.playbackController.onTrackDeletedFromPlayback(track)
                }
                is DeleteResult.NeedsPermission -> {
                    // Stay strictly inside the notification/lockscreen card — never prompt inside the app!
                    enterPermissionPromptState()
                }
                is DeleteResult.Error -> {
                    clearPendingDeleteState()
                }
            }
        }
    }

    private fun openAndroidDeletePermissionFromNotification() {
        clearPendingDeleteState()
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }.onFailure {
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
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
        flushTrackEngagement(wasSkipped = false)
        if (stopOnTaskClear || !exoPlayer.playWhenReady) {
            pauseAllPlayersAndStopSelf()
        }
    }

    override fun onDestroy() {
        flushTrackEngagement(wasSkipped = false)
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
                .add(cmdCycleRepeat)
                .add(cmdToggleShuffle)
                .add(cmdRequestDelete)
                .add(cmdConfirmDelete)
                .add(cmdCancelDelete)
                .add(cmdOpenPermission)
                .build()

            val prefs = when (deleteStage) {
                NotificationDeleteStage.NONE -> buildNormalMediaButtons()
                NotificationDeleteStage.CONFIRM_DELETE -> buildConfirmDeleteButtons()
                NotificationDeleteStage.NEED_PERMISSION -> buildPermissionPromptButtons()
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
                ACTION_CYCLE_REPEAT -> {
                    exoPlayer.repeatMode = when (exoPlayer.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    mediaSession?.setMediaButtonPreferences(buildNormalMediaButtons())
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_TOGGLE_SHUFFLE -> {
                    exoPlayer.shuffleModeEnabled = !exoPlayer.shuffleModeEnabled
                    mediaSession?.setMediaButtonPreferences(buildNormalMediaButtons())
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_REQUEST_DELETE -> {
                    enterPendingDeleteState()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_CONFIRM_DELETE -> {
                    executeConfirmedDelete()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_OPEN_DELETE_PERMISSION -> {
                    openAndroidDeletePermissionFromNotification()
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

    private inner class MusicWizSessionPlayer(player: Player) : ForwardingPlayer(player) {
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
            if (deleteStage != NotificationDeleteStage.NONE) {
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
            if (deleteStage == NotificationDeleteStage.NONE) return baseItem
            return baseItem.buildUpon()
                .setMediaMetadata(mediaMetadata)
                .build()
        }

        override fun getMediaMetadata(): MediaMetadata {
            val base = super.getMediaMetadata()
            val pendingId = pendingDeleteMediaId
            val songTitle = base.title?.toString().orEmpty().ifBlank {
                pendingId?.let { app.playbackController.findTrackById(it)?.title } ?: "this song"
            }
            return when (deleteStage) {
                NotificationDeleteStage.NONE -> base
                NotificationDeleteStage.CONFIRM_DELETE -> base.buildUpon()
                    .setTitle("Delete permanently?")
                    .setDisplayTitle("Delete permanently?")
                    .setArtist("OK to delete • Cancel to keep — $songTitle")
                    .setSubtitle("OK to delete • Cancel to keep")
                    .build()
                NotificationDeleteStage.NEED_PERMISSION -> base.buildUpon()
                    .setTitle("Permission needed to delete")
                    .setDisplayTitle("Permission needed to delete")
                    .setArtist("Tap ✓ or card to allow file access (unlock if locked)")
                    .setSubtitle("Tap ✓ to open Android permissions")
                    .build()
            }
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

        const val ACTION_CYCLE_REPEAT = "com.musicwiz.player.action.CYCLE_REPEAT"
        const val ACTION_TOGGLE_SHUFFLE = "com.musicwiz.player.action.TOGGLE_SHUFFLE"
        const val ACTION_REQUEST_DELETE = "com.musicwiz.player.action.REQUEST_DELETE"
        const val ACTION_CONFIRM_DELETE = "com.musicwiz.player.action.CONFIRM_DELETE"
        const val ACTION_CANCEL_DELETE = "com.musicwiz.player.action.CANCEL_DELETE"
        const val ACTION_OPEN_DELETE_PERMISSION = "com.musicwiz.player.action.OPEN_DELETE_PERMISSION"
        const val ACTION_STOP_PLAYBACK = "com.musicwiz.player.action.STOP_PLAYBACK"
    }
}
