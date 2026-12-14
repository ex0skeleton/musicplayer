package com.musicwiz.player

import com.musicwiz.player.data.YouTubeExtractorService
import com.musicwiz.player.model.AppSettings
import com.musicwiz.player.model.LibraryBackupPayload
import com.musicwiz.player.model.OuterTab
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicWizUnitTests {

    @Test
    fun outerTabEncodingRoundTripPreservesOrderAndDeduplicates() {
        val encoded = OuterTab.encodeTabs(
            listOf(OuterTab.HOME, OuterTab.PLAYLISTS, OuterTab.HOME, OuterTab.SONGS, OuterTab.LIBRARY)
        )
        assertEquals("HLSM", encoded)
        val decoded = OuterTab.decodeTabs(encoded)
        assertEquals(
            listOf(OuterTab.HOME, OuterTab.PLAYLISTS, OuterTab.SONGS, OuterTab.LIBRARY),
            decoded
        )
    }

    @Test
    fun outerTabAllSevenTabsRoundTrip() {
        val all = OuterTab.entries
        val encoded = OuterTab.encodeTabs(all)
        assertEquals("HSFABLM", encoded)
        assertEquals(all, OuterTab.decodeTabs(encoded))
    }

    @Test
    fun youtubeVirtualUriRoundTripsVideoId() {
        val uri = YouTubeExtractorService.ytVirtualUri("dQw4w9WgXcQ")
        assertEquals("musicwiz://yt/dQw4w9WgXcQ", uri)
        assertEquals("dQw4w9WgXcQ", YouTubeExtractorService.parseVirtualVideoId(uri))
        assertNull(YouTubeExtractorService.parseVirtualVideoId("content://media/external/audio/1"))
    }

    @Test
    fun youtubePlaylistAndVideoUrlParsing() {
        val listRegex = Regex("[?&]list=([A-Za-z0-9_-]+)")
        val url1 = "https://www.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI"
        val url2 = "https://music.youtube.com/watch?v=5qap5aO4i9A&list=OLAK5uy_n1234567890"
        assertEquals("PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI", listRegex.find(url1)?.groupValues?.get(1))
        assertEquals("OLAK5uy_n1234567890", listRegex.find(url2)?.groupValues?.get(1))
    }

    @Test
    fun backupPayloadSerializesAndDeserializesCleanly() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val payload = LibraryBackupPayload(
            settings = AppSettings(
                seekIncrementSec = 15,
                pureBlack = true,
                streamOnMobileData = true,
                lockscreenDeleteConfirmTimeoutSec = 20
            ),
            playlists = emptyList(),
            likedTrackIds = listOf("local_1"),
            recentHistory = emptyList(),
            searchHistory = listOf("lofi beats")
        )
        val raw = json.encodeToString(payload)
        val decoded = json.decodeFromString<LibraryBackupPayload>(raw)
        assertEquals(15, decoded.settings.seekIncrementSec)
        assertTrue(decoded.settings.pureBlack)
        assertTrue(decoded.settings.streamOnMobileData)
        assertEquals(20, decoded.settings.lockscreenDeleteConfirmTimeoutSec)
        assertEquals(listOf("lofi beats"), decoded.searchHistory)
    }
}
