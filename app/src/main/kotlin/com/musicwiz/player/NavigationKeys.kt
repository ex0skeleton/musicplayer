package com.musicwiz.player

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

enum class SettingsSection(val title: String) {
    LIBRARY_AND_CONTENT("Library & Content"),
    LOCAL_PLAYER("Local Player Settings"),
    APPEARANCE("Appearance"),
    INTERFACE("Interface"),
    PLAYER_AND_AUDIO("Player & Audio"),
    BACKUP_AND_RESTORE("Backup & Restore"),
    STORAGE("Storage"),
    EXPERIMENTAL("Experimental"),
    ABOUT("About MusicWiz")
}

@Serializable
data object MainRoute : NavKey

@Serializable
data object SearchRoute : NavKey

@Serializable
data object HistoryRoute : NavKey

@Serializable
data object LikedSongsRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data class SettingsSectionRoute(val section: SettingsSection) : NavKey

@Serializable
data class PlaylistDetailRoute(val playlistId: String) : NavKey

@Serializable
data class AlbumDetailRoute(val albumName: String) : NavKey

@Serializable
data class ArtistDetailRoute(val artistName: String) : NavKey

@Serializable
data class FolderDetailRoute(val folderPath: String) : NavKey
