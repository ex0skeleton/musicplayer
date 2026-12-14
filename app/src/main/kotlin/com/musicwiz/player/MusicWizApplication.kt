package com.musicwiz.player

import android.app.Application
import com.musicwiz.player.data.LibraryRepository
import com.musicwiz.player.data.LocalMediaScanner
import com.musicwiz.player.data.SettingsRepository
import com.musicwiz.player.data.YouTubeExtractorService
import com.musicwiz.player.playback.PlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MusicWizApplication : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var localMediaScanner: LocalMediaScanner
        private set

    lateinit var youTubeExtractor: YouTubeExtractorService
        private set

    lateinit var libraryRepository: LibraryRepository
        private set

    lateinit var playbackController: PlaybackController
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        localMediaScanner = LocalMediaScanner(this)
        youTubeExtractor = YouTubeExtractorService(this)
        libraryRepository = LibraryRepository(
            context = this,
            settingsRepository = settingsRepository,
            localMediaScanner = localMediaScanner,
            youTubeExtractor = youTubeExtractor
        )
        playbackController = PlaybackController(
            context = this,
            libraryRepository = libraryRepository,
            settingsRepository = settingsRepository
        )

        appScope.launch {
            libraryRepository.initialize()
        }
    }
}
