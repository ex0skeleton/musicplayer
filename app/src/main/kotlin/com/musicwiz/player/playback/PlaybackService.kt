package com.musicwiz.player.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.google.common.collect.ImmutableList
import com.musicwiz.player.MainActivity
import com.musicwiz.player.MusicWizApplication
import com.musicwiz.player.R
import com.musicwiz.player.data.DeleteResult
import com.musicwiz.player.data.YouTubeExtractorService
import com.musicwiz.player.model.AudioQualityOption
import com.musicwiz.player.model.Track
import com.musicwiz.player.ui.components.formatDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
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
    private var mediaSession: MediaSession? = null
    private lateinit var imageLoader: ImageLoader

    private var deleteStage: NotificationDeleteStage = NotificationDeleteStage.NONE
    private var pendingDeleteMediaId: String? = null
    private var pendingAutoCancelRunnable: Runnable? = null

    private var cachedArtUri: String? = null
    private var cachedArtBitmap: Bitmap? = null
    private var artLoadJob: Job? = null
    private var progressTickJob: Job? = null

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
        imageLoader = ImageLoader(this)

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
                    clearPendingDeleteState(refresh = false)
                }

                val item = mediaItem ?: run {
                    currentTrackRef = null
                    refreshNotificationNow()
                    return
                }
                val track = app.playbackController.findTrackById(item.mediaId)
                currentTrackRef = track
                currentTrackStartedWallMs = System.currentTimeMillis()
                if (track != null) {
                    serviceScope.launch { app.libraryRepository.recordListen(track) }
                    loadNotificationArtIfNeeded(track.artworkUri)
                } else {
                    cachedArtUri = null
                    cachedArtBitmap = null
                }
                refreshNotificationNow()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                refreshNotificationNow()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                refreshNotificationNow()
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                refreshNotificationNow()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    flushTrackEngagement(wasSkipped = false)
                }
                refreshNotificationNow()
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

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_PLAYER, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(openAppIntent)
            .build()

        setMediaNotificationProvider(CustomCardNotificationProvider())

        startProgressNotificationTicker()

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

    private fun startProgressNotificationTicker() {
        progressTickJob?.cancel()
        progressTickJob = serviceScope.launch {
            while (isActive) {
                if (exoPlayer.isPlaying && deleteStage == NotificationDeleteStage.NONE && exoPlayer.mediaItemCount > 0) {
                    refreshNotificationNow()
                }
                delay(1000L)
            }
        }
    }

    private fun loadNotificationArtIfNeeded(artUri: String?) {
        if (artUri == cachedArtUri && cachedArtBitmap != null) return
        cachedArtUri = artUri
        artLoadJob?.cancel()
        if (artUri.isNullOrBlank()) {
            cachedArtBitmap = null
            return
        }
        artLoadJob = serviceScope.launch(Dispatchers.IO) {
            val req = ImageRequest.Builder(this@PlaybackService)
                .data(artUri)
                .size(192, 192)
                .build()
            val result = runCatching { imageLoader.execute(req) }.getOrNull()
            val bmp = (result as? SuccessResult)?.image?.toBitmap()
            if (bmp != null && cachedArtUri == artUri) {
                cachedArtBitmap = bmp
                mainHandler.post { refreshNotificationNow() }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PREV -> {
                clearPendingDeleteState(refresh = false)
                if (exoPlayer.hasPreviousMediaItem()) {
                    exoPlayer.seekToPreviousMediaItem()
                } else if (exoPlayer.mediaItemCount > 0) {
                    exoPlayer.seekTo(0L)
                }
                refreshNotificationNow()
            }
            ACTION_PLAY_PAUSE -> {
                if (exoPlayer.isPlaying || exoPlayer.playWhenReady) {
                    exoPlayer.pause()
                } else {
                    if (exoPlayer.playbackState == Player.STATE_IDLE) exoPlayer.prepare()
                    exoPlayer.play()
                }
                refreshNotificationNow()
            }
            ACTION_NEXT -> {
                clearPendingDeleteState(refresh = false)
                if (exoPlayer.hasNextMediaItem()) {
                    exoPlayer.seekToNextMediaItem()
                } else if (exoPlayer.mediaItemCount > 0) {
                    exoPlayer.seekTo(0, 0L)
                }
                refreshNotificationNow()
            }
            ACTION_TOGGLE_SHUFFLE -> {
                exoPlayer.shuffleModeEnabled = !exoPlayer.shuffleModeEnabled
                refreshNotificationNow()
            }
            ACTION_CYCLE_REPEAT -> {
                exoPlayer.repeatMode = when (exoPlayer.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                refreshNotificationNow()
            }
            ACTION_REQUEST_DELETE -> enterPendingDeleteState()
            ACTION_CONFIRM_DELETE -> executeConfirmedNotificationDelete()
            ACTION_CANCEL_DELETE -> clearPendingDeleteState(refresh = true)
            ACTION_STOP_PLAYBACK -> {
                flushTrackEngagement(wasSkipped = false)
                clearPendingDeleteState(refresh = false)
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                stopForeground(STOP_FOREGROUND_REMOVE)
                getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
            }
        }
        return super.onStartCommand(intent, flags, startId)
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

    private fun enterPendingDeleteState() {
        val current = exoPlayer.currentMediaItem ?: return
        pendingDeleteMediaId = current.mediaId
        deleteStage = NotificationDeleteStage.CONFIRM_DELETE
        scheduleDeleteAutoCancel()
        refreshNotificationNow()
    }

    private fun scheduleDeleteAutoCancel() {
        pendingAutoCancelRunnable?.let { mainHandler.removeCallbacks(it) }
        val autoCancel = Runnable { clearPendingDeleteState(refresh = true) }
        pendingAutoCancelRunnable = autoCancel
        mainHandler.postDelayed(autoCancel, deleteTimeoutSec * 1000L)
    }

    private fun clearPendingDeleteState(refresh: Boolean) {
        if (deleteStage == NotificationDeleteStage.NONE && pendingDeleteMediaId == null) return
        deleteStage = NotificationDeleteStage.NONE
        pendingDeleteMediaId = null
        pendingAutoCancelRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingAutoCancelRunnable = null
        if (refresh) refreshNotificationNow()
    }

    private fun executeConfirmedNotificationDelete() {
        val targetId = pendingDeleteMediaId ?: exoPlayer.currentMediaItem?.mediaId ?: return
        val track = app.playbackController.findTrackById(targetId)
        if (track == null) {
            clearPendingDeleteState(refresh = false)
            removeMediaItemById(targetId)
            refreshNotificationNow()
            return
        }

        serviceScope.launch {
            when (app.libraryRepository.deleteTrackPermanently(track)) {
                is DeleteResult.Success -> {
                    clearPendingDeleteState(refresh = false)
                    removeMediaItemById(track.id)
                    app.playbackController.onTrackDeletedFromPlayback(track)
                    refreshNotificationNow()
                }
                is DeleteResult.NeedsPermission -> {
                    // Stay strictly inside the notification card (locked or unlocked):
                    // show "Grant Access" button right inside the card without prompting inside the app!
                    deleteStage = NotificationDeleteStage.NEED_PERMISSION
                    scheduleDeleteAutoCancel()
                    refreshNotificationNow()
                }
                is DeleteResult.Error -> {
                    clearPendingDeleteState(refresh = true)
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
            stopForeground(STOP_FOREGROUND_REMOVE)
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        } else if (wasCurrent && wasPlaying) {
            exoPlayer.prepare()
            exoPlayer.play()
        }
    }

    private fun refreshNotificationNow() {
        if (exoPlayer.mediaItemCount == 0) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildPlaybackNotification())
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, PlaybackService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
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

    private fun buildPlaybackNotification(): Notification {
        val item = exoPlayer.currentMediaItem
        val track = item?.mediaId?.let { app.playbackController.findTrackById(it) }
        val songTitle = track?.title
            ?: item?.mediaMetadata?.title?.toString()
            ?: "MusicWiz"
        val songArtist = track?.artist
            ?: item?.mediaMetadata?.artist?.toString()
            ?: ""

        val isPlaying = exoPlayer.isPlaying || (exoPlayer.playWhenReady && exoPlayer.playbackState == Player.STATE_BUFFERING)
        val shuffleOn = exoPlayer.shuffleModeEnabled
        val repeatMode = exoPlayer.repeatMode
        val durationMs = exoPlayer.duration.takeIf { it > 0 } ?: track?.durationMs ?: 0L
        val posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        val progressRatio = if (durationMs > 0L) ((posMs * 1000L) / durationMs).toInt().coerceIn(0, 1000) else 0

        val compact = RemoteViews(packageName, R.layout.notification_music_compact)
        val expanded = RemoteViews(packageName, R.layout.notification_music_expanded)

        listOf(compact, expanded).forEach { rv ->
            if (cachedArtBitmap != null) {
                rv.setImageViewBitmap(R.id.notif_art, cachedArtBitmap)
            } else {
                rv.setImageViewResource(R.id.notif_art, R.drawable.musicwiz_logo)
            }
        }

        when (deleteStage) {
            NotificationDeleteStage.NONE -> {
                compact.setTextViewText(R.id.notif_title, songTitle)
                compact.setTextViewText(R.id.notif_subtitle, songArtist)
                compact.setViewVisibility(R.id.compact_controls_normal, View.VISIBLE)
                compact.setViewVisibility(R.id.compact_controls_confirm, View.GONE)

                expanded.setTextViewText(R.id.notif_title, songTitle)
                expanded.setTextViewText(R.id.notif_subtitle, songArtist)
                expanded.setViewVisibility(R.id.expanded_normal_panel, View.VISIBLE)
                expanded.setViewVisibility(R.id.expanded_confirm_panel, View.GONE)

                val modeLabel = buildString {
                    append(if (shuffleOn) "Shuffle ON" else "Shuffle OFF")
                    append(" • ")
                    append(
                        when (repeatMode) {
                            Player.REPEAT_MODE_ALL -> "Loop All"
                            Player.REPEAT_MODE_ONE -> "Loop Single"
                            else -> "Loop OFF"
                        }
                    )
                }
                expanded.setTextViewText(R.id.notif_mode_status, modeLabel)
                expanded.setProgressBar(R.id.notif_progress, 1000, progressRatio, false)
                expanded.setTextViewText(
                    R.id.notif_time,
                    "${formatDuration(posMs)} / ${formatDuration(durationMs)}"
                )

                val playPauseRes = if (isPlaying) R.drawable.ic_notif_pause else R.drawable.ic_notif_play
                compact.setImageViewResource(R.id.btn_compact_play_pause, playPauseRes)
                expanded.setImageViewResource(R.id.btn_play_pause, playPauseRes)

                expanded.setInt(
                    R.id.btn_shuffle,
                    "setBackgroundResource",
                    if (shuffleOn) R.drawable.bg_notif_pill else android.R.color.transparent
                )
                val repeatIcon = if (repeatMode == Player.REPEAT_MODE_ONE) {
                    R.drawable.ic_notif_repeat_one
                } else {
                    R.drawable.ic_notif_repeat
                }
                expanded.setImageViewResource(R.id.btn_repeat, repeatIcon)
                expanded.setInt(
                    R.id.btn_repeat,
                    "setBackgroundResource",
                    if (repeatMode != Player.REPEAT_MODE_OFF) R.drawable.bg_notif_pill else android.R.color.transparent
                )

                compact.setOnClickPendingIntent(R.id.btn_compact_prev, servicePendingIntent(ACTION_PREV, 101))
                compact.setOnClickPendingIntent(R.id.btn_compact_play_pause, servicePendingIntent(ACTION_PLAY_PAUSE, 102))
                compact.setOnClickPendingIntent(R.id.btn_compact_next, servicePendingIntent(ACTION_NEXT, 103))
                compact.setOnClickPendingIntent(R.id.btn_compact_delete, servicePendingIntent(ACTION_REQUEST_DELETE, 104))

                expanded.setOnClickPendingIntent(R.id.btn_prev, servicePendingIntent(ACTION_PREV, 201))
                expanded.setOnClickPendingIntent(R.id.btn_play_pause, servicePendingIntent(ACTION_PLAY_PAUSE, 202))
                expanded.setOnClickPendingIntent(R.id.btn_next, servicePendingIntent(ACTION_NEXT, 203))
                expanded.setOnClickPendingIntent(R.id.btn_shuffle, servicePendingIntent(ACTION_TOGGLE_SHUFFLE, 204))
                expanded.setOnClickPendingIntent(R.id.btn_repeat, servicePendingIntent(ACTION_CYCLE_REPEAT, 205))
                expanded.setOnClickPendingIntent(R.id.btn_delete, servicePendingIntent(ACTION_REQUEST_DELETE, 206))
            }

            NotificationDeleteStage.CONFIRM_DELETE -> {
                compact.setTextViewText(R.id.notif_title, "Delete permanently?")
                compact.setTextViewText(R.id.notif_subtitle, songTitle)
                compact.setViewVisibility(R.id.compact_controls_normal, View.GONE)
                compact.setViewVisibility(R.id.compact_controls_confirm, View.VISIBLE)
                compact.setTextViewText(R.id.btn_compact_ok, "OK")
                compact.setOnClickPendingIntent(R.id.btn_compact_ok, servicePendingIntent(ACTION_CONFIRM_DELETE, 301))
                compact.setOnClickPendingIntent(R.id.btn_compact_cancel, servicePendingIntent(ACTION_CANCEL_DELETE, 302))

                expanded.setTextViewText(R.id.notif_title, "Delete permanently?")
                expanded.setTextViewText(R.id.notif_subtitle, songTitle)
                expanded.setTextViewText(R.id.notif_mode_status, "Permanently deletes this track")
                expanded.setViewVisibility(R.id.expanded_normal_panel, View.GONE)
                expanded.setViewVisibility(R.id.expanded_confirm_panel, View.VISIBLE)
                expanded.setTextViewText(R.id.btn_confirm_ok, "OK")
                expanded.setOnClickPendingIntent(R.id.btn_confirm_ok, servicePendingIntent(ACTION_CONFIRM_DELETE, 303))
                expanded.setOnClickPendingIntent(R.id.btn_confirm_cancel, servicePendingIntent(ACTION_CANCEL_DELETE, 304))
            }

            NotificationDeleteStage.NEED_PERMISSION -> {
                compact.setTextViewText(R.id.notif_title, "Permission needed to delete")
                compact.setTextViewText(R.id.notif_subtitle, "Tap Grant Access (unlock if locked)")
                compact.setViewVisibility(R.id.compact_controls_normal, View.GONE)
                compact.setViewVisibility(R.id.compact_controls_confirm, View.VISIBLE)
                compact.setTextViewText(R.id.btn_compact_ok, "Allow")
                compact.setOnClickPendingIntent(R.id.btn_compact_ok, permissionActivityPendingIntent())
                compact.setOnClickPendingIntent(R.id.btn_compact_cancel, servicePendingIntent(ACTION_CANCEL_DELETE, 401))

                expanded.setTextViewText(R.id.notif_title, "Permission needed to delete")
                expanded.setTextViewText(R.id.notif_subtitle, "Enable All Files Access in Android Settings")
                expanded.setTextViewText(R.id.notif_mode_status, "If locked, phone will prompt to unlock first")
                expanded.setViewVisibility(R.id.expanded_normal_panel, View.GONE)
                expanded.setViewVisibility(R.id.expanded_confirm_panel, View.VISIBLE)
                expanded.setTextViewText(R.id.btn_confirm_ok, "Grant Access")
                expanded.setOnClickPendingIntent(R.id.btn_confirm_ok, permissionActivityPendingIntent())
                expanded.setOnClickPendingIntent(R.id.btn_confirm_cancel, servicePendingIntent(ACTION_CANCEL_DELETE, 402))
            }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_music)
            .setContentTitle(songTitle)
            .setContentText(songArtist)
            .setContentIntent(openAppPendingIntent())
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCustomContentView(compact)
            .setCustomBigContentView(expanded)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .build()
    }

    private inner class CustomCardNotificationProvider : MediaNotification.Provider {
        override fun createNotification(
            mediaSession: MediaSession,
            mediaButtonPreferences: ImmutableList<CommandButton>,
            actionFactory: MediaNotification.ActionFactory,
            onNotificationChangedCallback: MediaNotification.Provider.Callback
        ): MediaNotification {
            return MediaNotification(NOTIFICATION_ID, buildPlaybackNotification())
        }

        override fun handleCustomCommand(
            session: MediaSession,
            action: String,
            extras: Bundle
        ): Boolean = false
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
        progressTickJob?.cancel()
        artLoadJob?.cancel()
        pendingAutoCancelRunnable?.let { mainHandler.removeCallbacks(it) }
        mediaSession?.run {
            exoPlayer.release()
            release()
            mediaSession = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "musicwiz_playback_channel"
        const val NOTIFICATION_ID = 1001
        const val EXTRA_OPEN_PLAYER = "open_player_sheet"

        const val ACTION_PREV = "com.musicwiz.player.action.PREV"
        const val ACTION_PLAY_PAUSE = "com.musicwiz.player.action.PLAY_PAUSE"
        const val ACTION_NEXT = "com.musicwiz.player.action.NEXT"
        const val ACTION_TOGGLE_SHUFFLE = "com.musicwiz.player.action.TOGGLE_SHUFFLE"
        const val ACTION_CYCLE_REPEAT = "com.musicwiz.player.action.CYCLE_REPEAT"
        const val ACTION_REQUEST_DELETE = "com.musicwiz.player.action.REQUEST_DELETE"
        const val ACTION_CONFIRM_DELETE = "com.musicwiz.player.action.CONFIRM_DELETE"
        const val ACTION_CANCEL_DELETE = "com.musicwiz.player.action.CANCEL_DELETE"
        const val ACTION_STOP_PLAYBACK = "com.musicwiz.player.action.STOP_PLAYBACK"
    }
}
