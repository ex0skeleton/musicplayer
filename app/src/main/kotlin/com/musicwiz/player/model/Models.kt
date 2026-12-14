package com.musicwiz.player.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

@Serializable
enum class TrackSource {
    LOCAL,
    YOUTUBE
}

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUri: String? = null,
    val mediaUri: String,
    val localFilePath: String? = null,
    val mediaStoreId: Long? = null,
    val folderPath: String? = null,
    val folderName: String? = null,
    val source: TrackSource = TrackSource.LOCAL,
    val youtubeVideoId: String? = null,
    val playlistId: String? = null,
    val dateAddedSec: Long = 0L,
    val isLiked: Boolean = false
)

@Serializable
data class MusicPlaylist(
    val id: String,
    val name: String,
    val description: String = "",
    val artworkUri: String? = null,
    val source: TrackSource = TrackSource.LOCAL,
    val youtubePlaylistId: String? = null,
    val youtubeUrl: String? = null,
    val tracks: List<Track> = emptyList(),
    val isReadOnlySync: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class ArtistSummary(
    val name: String,
    val songCount: Int,
    val artworkUri: String?,
    val tracks: List<Track>
)

data class AlbumSummary(
    val name: String,
    val artist: String,
    val songCount: Int,
    val artworkUri: String?,
    val tracks: List<Track>
)

data class FolderSummary(
    val path: String,
    val name: String,
    val songCount: Int,
    val tracks: List<Track>
)

/**
 * OuterTune-inspired primary navigation tabs.
 * Codes: H=Home, S=Songs, F=Folders, A=Artists, B=Albums, L=Playlists, M=Library
 */
enum class OuterTab(
    val code: Char,
    val label: String,
    val route: String,
    val icon: ImageVector
) {
    HOME('H', "Home", "home", Icons.Rounded.Home),
    SONGS('S', "Songs", "songs", Icons.Rounded.MusicNote),
    FOLDERS('F', "Folders", "folders", Icons.Rounded.Folder),
    ARTISTS('A', "Artists", "artists", Icons.Rounded.Person),
    ALBUMS('B', "Albums", "albums", Icons.Rounded.Album),
    PLAYLISTS('L', "Playlists", "playlists", Icons.AutoMirrored.Rounded.QueueMusic),
    LIBRARY('M', "Library", "library", Icons.Rounded.LibraryMusic);

    companion object {
        const val DEFAULT_ENABLED_CODES = "HSLM"

        fun decodeTabs(codes: String): List<OuterTab> {
            val map = entries.associateBy { it.code }
            val resolved = codes.mapNotNull { map[it] }.distinct()
            return resolved.ifEmpty { listOf(HOME, SONGS, PLAYLISTS, LIBRARY) }
        }

        fun encodeTabs(tabs: List<OuterTab>): String =
            tabs.distinct().joinToString("") { it.code.toString() }
    }
}

enum class LibraryFilter(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    FOLDERS("Folders"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists")
}

enum class SongSortOrder(val label: String) {
    TITLE("Title"),
    ARTIST("Artist"),
    DATE_ADDED("Recently added"),
    DURATION("Duration")
}

enum class DarkModeOption(val label: String) {
    ON("Charcoal Dark"),
    OFF("Light"),
    AUTO("Follow System")
}

enum class PlayerBackgroundStyle(val label: String) {
    GRADIENT("Charcoal Plum Gradient"),
    BLUR("Blurred Artwork"),
    FOLLOW_THEME("Follow Theme")
}

enum class AudioQualityOption(val label: String) {
    AUTO("Auto"),
    HIGH("High"),
    LOW("Low (Data Saver)")
}

enum class LyricsPositionOption(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

enum class ScannerSensitivityOption(val label: String) {
    ALL("All audio files"),
    SKIP_SHORT_10S("Skip clips under 10s"),
    SKIP_SHORT_30S("Skip clips under 30s")
}

@Serializable
data class AppSettings(
    // Appearance
    val darkMode: DarkModeOption = DarkModeOption.ON,
    val dynamicTheme: Boolean = false,
    val pureBlack: Boolean = false,
    val highContrast: Boolean = false,
    val slimNavBar: Boolean = false,
    val playerBackgroundStyle: PlayerBackgroundStyle = PlayerBackgroundStyle.GRADIENT,

    // Interface
    val enabledTabCodes: String = OuterTab.DEFAULT_ENABLED_CODES,
    val defaultOpenTabRoute: String = OuterTab.HOME.route,
    val swipeToQueue: Boolean = true,
    val swipeToSkip: Boolean = true,
    val lyricsPosition: LyricsPositionOption = LyricsPositionOption.CENTER,
    val lyricsFontSizeSp: Int = 18,
    val lyricsMultiline: Boolean = true,

    // Library & Content
    val pauseListenHistory: Boolean = false,
    val pauseSearchHistory: Boolean = false,
    val streamOnMobileData: Boolean = true,
    val readOnlyYoutubeSync: Boolean = false,

    // Local Player
    val includedScanPaths: List<String> = emptyList(),
    val excludedScanPaths: List<String> = listOf("WhatsApp Audio", "Recordings", "Notifications", "Ringtones"),
    val scannerSensitivity: ScannerSensitivityOption = ScannerSensitivityOption.SKIP_SHORT_10S,
    val strictFileExtensions: Boolean = false,

    // Player & Audio
    val audioQuality: AudioQualityOption = AudioQualityOption.AUTO,
    val audioNormalization: Boolean = false,
    val skipSilence: Boolean = false,
    val autoLoadMore: Boolean = true,
    val seekIncrementSec: Int = 10,
    val autoSkipOnError: Boolean = true,
    val stopMusicOnTaskClear: Boolean = false,

    // Storage
    val maxSongCacheMb: Int = 256,

    // Experimental
    val lockscreenDeleteConfirmTimeoutSec: Int = 15,
    val showDebugDiagnostics: Boolean = false
)

@Serializable
data class TrackStats(
    val trackId: String,
    val playCount: Int = 0,
    val longPlayCount: Int = 0,
    val skipCount: Int = 0,
    val totalListenMs: Long = 0L,
    val lastPlayedAtMs: Long = 0L
)

@Serializable
data class PlaybackResumeState(
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0
)

@Serializable
data class LibraryBackupPayload(
    val version: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val settings: AppSettings,
    val playlists: List<MusicPlaylist>,
    val likedTrackIds: List<String>,
    val recentHistory: List<Track>,
    val searchHistory: List<String>
)
