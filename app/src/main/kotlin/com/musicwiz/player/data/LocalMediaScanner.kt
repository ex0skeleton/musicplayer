package com.musicwiz.player.data

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.musicwiz.player.model.AppSettings
import com.musicwiz.player.model.ScannerSensitivityOption
import com.musicwiz.player.model.Track
import com.musicwiz.player.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed interface DeleteResult {
    data class Success(val track: Track) : DeleteResult
    data class NeedsPermission(val intentSender: IntentSender?, val message: String) : DeleteResult
    data class Error(val message: String) : DeleteResult
}

class LocalMediaScanner(private val context: Context) {

    fun hasAudioReadPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasSilentDeletePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    suspend fun scanLocalTracks(settings: AppSettings): List<Track> = withContext(Dispatchers.IO) {
        if (!hasAudioReadPermission() && !hasSilentDeletePermission()) {
            return@withContext emptyList()
        }

        val tracks = mutableListOf<Track>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.MIME_TYPE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection += MediaStore.Audio.Media.RELATIVE_PATH
        }

        val minDurationMs = when (settings.scannerSensitivity) {
            ScannerSensitivityOption.ALL -> 0L
            ScannerSensitivityOption.SKIP_SHORT_10S -> 10_000L
            ScannerSensitivityOption.SKIP_SHORT_30S -> 30_000L
        }

        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        runCatching {
            context.contentResolver.query(
                collection,
                projection.toTypedArray(),
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.MIME_TYPE} LIKE 'audio/%'",
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val durationMs = cursor.getLong(durationCol)
                    if (durationMs < minDurationMs) continue

                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    if (filePath != null && !File(filePath).exists()) continue

                    if (settings.strictFileExtensions && filePath != null) {
                        val ext = filePath.substringAfterLast('.', "").lowercase()
                        if (ext !in setOf("mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "alac")) {
                            continue
                        }
                    }

                    val relPath = if (relCol >= 0) cursor.getString(relCol) else null
                    val parentFolder = filePath?.let { File(it).parent }
                        ?: relPath?.trimEnd('/')
                        ?: "Music"
                    val folderName = File(parentFolder).name.ifBlank { "Internal Storage" }

                    val matchesExcluded = settings.excludedScanPaths.any { ex ->
                        ex.isNotBlank() && parentFolder.contains(ex, ignoreCase = true)
                    }
                    if (matchesExcluded) continue

                    if (settings.includedScanPaths.isNotEmpty()) {
                        val matchesIncluded = settings.includedScanPaths.any { inc ->
                            inc.isNotBlank() && parentFolder.contains(inc, ignoreCase = true)
                        }
                        if (!matchesIncluded) continue
                    }

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    )
                    val albumId = cursor.getLong(albumIdCol)
                    val artworkUri = if (albumId > 0) {
                        "content://media/external/audio/albumart/$albumId"
                    } else null

                    val rawTitle = cursor.getString(titleCol).orEmpty()
                    val fallbackTitle = filePath?.let { File(it).nameWithoutExtension } ?: "Unknown Track"
                    val artist = cursor.getString(artistCol)?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    } ?: "Unknown Artist"
                    val album = cursor.getString(albumCol)?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    } ?: ""

                    tracks += Track(
                        id = "local_$mediaId",
                        title = rawTitle.ifBlank { fallbackTitle },
                        artist = artist,
                        album = album,
                        durationMs = durationMs,
                        artworkUri = artworkUri,
                        mediaUri = contentUri.toString(),
                        localFilePath = filePath,
                        mediaStoreId = mediaId,
                        folderPath = parentFolder,
                        folderName = folderName,
                        source = TrackSource.LOCAL,
                        dateAddedSec = cursor.getLong(dateCol)
                    )
                }
            }
        }
        tracks
    }

    suspend fun deleteLocalTrackPermanently(track: Track): DeleteResult = withContext(Dispatchers.IO) {
        val filePath = track.localFilePath
        val mediaStoreUri = track.mediaStoreId?.let {
            ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it)
        } ?: runCatching { Uri.parse(track.mediaUri) }.getOrNull()

        // Step 1: Try direct physical file deletion first (works even on lockscreen when All Files Access is granted)
        var deletedPhysicalFile = false
        if (!filePath.isNullOrBlank()) {
            val file = File(filePath)
            if (!file.exists()) {
                deletedPhysicalFile = true
            } else {
                deletedPhysicalFile = runCatching { file.delete() }.getOrDefault(false)
            }
        }

        // Step 2: Remove MediaStore index entry
        if (mediaStoreUri != null && mediaStoreUri.scheme == "content") {
            try {
                val rows = context.contentResolver.delete(mediaStoreUri, null, null)
                if (deletedPhysicalFile || rows > 0) {
                    if (!filePath.isNullOrBlank()) {
                        MediaScannerConnection.scanFile(context, arrayOf(filePath), null, null)
                    }
                    return@withContext DeleteResult.Success(track)
                }
            } catch (sec: SecurityException) {
                if (deletedPhysicalFile) {
                    if (!filePath.isNullOrBlank()) {
                        MediaScannerConnection.scanFile(context, arrayOf(filePath), null, null)
                    }
                    return@withContext DeleteResult.Success(track)
                }
                val sender: IntentSender? = when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                        MediaStore.createDeleteRequest(context.contentResolver, listOf(mediaStoreUri)).intentSender
                    }
                    Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && sec is RecoverableSecurityException -> {
                        sec.userAction.actionIntent.intentSender
                    }
                    else -> null
                }
                return@withContext DeleteResult.NeedsPermission(
                    intentSender = sender,
                    message = "Grant 'All files access' in Local Player Settings to permanently delete while screen is locked."
                )
            } catch (e: Exception) {
                if (deletedPhysicalFile) {
                    return@withContext DeleteResult.Success(track)
                }
                return@withContext DeleteResult.Error(e.message ?: "Failed to delete file")
            }
        }

        if (deletedPhysicalFile) {
            return@withContext DeleteResult.Success(track)
        }
        DeleteResult.Error("Could not delete file. Grant 'All files access' in Settings > Local Player.")
    }
}
