package com.musicwiz.player.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.musicwiz.player.model.AudioQualityOption
import com.musicwiz.player.model.MusicPlaylist
import com.musicwiz.player.model.Track
import com.musicwiz.player.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class MusicWizOkHttpDownloader(private val client: OkHttpClient) : Downloader() {
    override fun execute(request: org.schabi.newpipe.extractor.downloader.Request): Response {
        val builder = Request.Builder()
            .url(request.url())
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            )

        request.headers().forEach { (key, values) ->
            builder.removeHeader(key)
            values.forEach { value ->
                builder.addHeader(key, value)
            }
        }

        val dataToSend = request.dataToSend()
        when (request.httpMethod().uppercase()) {
            "POST" -> builder.post((dataToSend ?: ByteArray(0)).toRequestBody(null))
            "PUT" -> builder.put((dataToSend ?: ByteArray(0)).toRequestBody(null))
            "DELETE" -> builder.delete((dataToSend ?: ByteArray(0)).toRequestBody(null))
            "HEAD" -> builder.head()
            else -> builder.get()
        }

        client.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", request.url())
            }
            val body = resp.body?.string().orEmpty()
            return Response(
                resp.code,
                resp.message,
                resp.headers.toMultimap(),
                body,
                resp.request.url.toString()
            )
        }
    }
}

sealed interface NetworkStatus {
    data object Wifi : NetworkStatus
    data object MobileData : NetworkStatus
    data object Offline : NetworkStatus
}

class YouTubeExtractorService(private val context: Context) {

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private data class CachedStreamUrl(val url: String, val expiresAtMs: Long)

    private val streamCache = ConcurrentHashMap<String, CachedStreamUrl>()

    @Volatile
    private var initialized = false

    private fun ensureInit() {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    NewPipe.init(MusicWizOkHttpDownloader(okHttpClient), Localization("en", "US"))
                    initialized = true
                }
            }
        }
    }

    fun getNetworkStatus(): NetworkStatus {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkStatus.Offline
        val network = cm.activeNetwork ?: return NetworkStatus.Offline
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkStatus.Offline
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return NetworkStatus.Offline
        }
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkStatus.Wifi
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkStatus.MobileData
            else -> NetworkStatus.Wifi
        }
    }

    fun canStreamOnline(allowMobileData: Boolean): Boolean {
        return when (getNetworkStatus()) {
            NetworkStatus.Wifi -> true
            NetworkStatus.MobileData -> allowMobileData
            NetworkStatus.Offline -> false
        }
    }

    fun extractPlaylistId(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        if (Regex("^[A-Za-z0-9_-]{12,}$").matches(trimmed) &&
            (trimmed.startsWith("PL") || trimmed.startsWith("OLAK") || trimmed.startsWith("RD") || trimmed.startsWith("UU") || trimmed.startsWith("LL"))
        ) {
            return trimmed
        }
        val listMatch = Regex("[?&]list=([A-Za-z0-9_-]+)").find(trimmed)
        return listMatch?.groupValues?.getOrNull(1)
    }

    fun extractVideoId(rawInput: String): String? {
        val trimmed = rawInput.trim()
        val patterns = listOf(
            Regex("(?:v=|youtu\\.be/|shorts/|embed/)([A-Za-z0-9_-]{11})"),
            Regex("^([A-Za-z0-9_-]{11})$")
        )
        for (p in patterns) {
            val m = p.find(trimmed)
            if (m != null) return m.groupValues[1]
        }
        return null
    }

    fun normalizePlaylistUrl(rawInput: String): String {
        val id = extractPlaylistId(rawInput)
        return if (id != null) {
            "https://www.youtube.com/playlist?list=$id"
        } else {
            rawInput.trim()
        }
    }

    suspend fun fetchPlaylist(rawInput: String, maxPages: Int = 4): Result<MusicPlaylist> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (getNetworkStatus() == NetworkStatus.Offline) {
                    error("No internet connection. Connect to Wi-Fi or mobile data.")
                }
                ensureInit()
                val normalizedUrl = normalizePlaylistUrl(rawInput)
                val info = PlaylistInfo.getInfo(ServiceList.YouTube, normalizedUrl)
                val playlistId = extractPlaylistId(normalizedUrl) ?: info.id

                val items = mutableListOf<StreamInfoItem>()
                items += info.relatedItems

                var currentPage = info.nextPage
                var pageIndex = 1
                while (currentPage != null && pageIndex < maxPages) {
                    val more = PlaylistInfo.getMoreItems(ServiceList.YouTube, normalizedUrl, currentPage)
                    items += more.items
                    currentPage = more.nextPage
                    pageIndex++
                }

                val tracks = items.mapNotNull { item ->
                    val vid = extractVideoId(item.url) ?: return@mapNotNull null
                    val thumb = item.thumbnails.maxByOrNull { it.height }?.url
                        ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
                    Track(
                        id = "yt_${playlistId}_$vid",
                        title = item.name.ifBlank { "YouTube Track" },
                        artist = item.uploaderName?.ifBlank { "YouTube" } ?: "YouTube",
                        album = info.name ?: "YouTube Playlist",
                        durationMs = (item.duration.takeIf { it > 0 } ?: 0L) * 1000L,
                        artworkUri = thumb,
                        mediaUri = ytVirtualUri(vid),
                        source = TrackSource.YOUTUBE,
                        youtubeVideoId = vid,
                        playlistId = "yt_pl_$playlistId"
                    )
                }

                val cover = info.thumbnails.maxByOrNull { it.height }?.url
                    ?: tracks.firstOrNull()?.artworkUri

                MusicPlaylist(
                    id = "yt_pl_$playlistId",
                    name = info.name.ifBlank { "YouTube Playlist" },
                    description = info.description?.content.orEmpty().ifBlank {
                        "${tracks.size} tracks • ${info.uploaderName ?: "YouTube"}"
                    },
                    artworkUri = cover,
                    source = TrackSource.YOUTUBE,
                    youtubePlaylistId = playlistId,
                    youtubeUrl = normalizedUrl,
                    tracks = tracks,
                    updatedAtMs = System.currentTimeMillis()
                )
            }
        }

    suspend fun searchYouTube(query: String): Result<Pair<List<Track>, List<MusicPlaylist>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (getNetworkStatus() == NetworkStatus.Offline) {
                    error("Offline — turn on Wi-Fi or mobile data to search YouTube.")
                }
                ensureInit()
                val searchInfo = SearchInfo.getInfo(
                    ServiceList.YouTube,
                    ServiceList.YouTube.searchQHFactory.fromQuery(query)
                )
                val tracks = mutableListOf<Track>()
                val playlists = mutableListOf<MusicPlaylist>()

                for (item in searchInfo.relatedItems) {
                    when (item) {
                        is StreamInfoItem -> {
                            val vid = extractVideoId(item.url) ?: continue
                            val thumb = item.thumbnails.maxByOrNull { it.height }?.url
                                ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
                            tracks += Track(
                                id = "yt_search_$vid",
                                title = item.name.ifBlank { "YouTube Track" },
                                artist = item.uploaderName?.ifBlank { "YouTube" } ?: "YouTube",
                                album = "YouTube",
                                durationMs = (item.duration.takeIf { it > 0 } ?: 0L) * 1000L,
                                artworkUri = thumb,
                                mediaUri = ytVirtualUri(vid),
                                source = TrackSource.YOUTUBE,
                                youtubeVideoId = vid
                            )
                        }
                        is PlaylistInfoItem -> {
                            val pid = extractPlaylistId(item.url) ?: continue
                            val thumb = item.thumbnails.maxByOrNull { it.height }?.url
                            playlists += MusicPlaylist(
                                id = "yt_pl_$pid",
                                name = item.name.ifBlank { "YouTube Playlist" },
                                description = "${item.streamCount.takeIf { it > 0 } ?: "?"} tracks • ${item.uploaderName ?: "YouTube"}",
                                artworkUri = thumb,
                                source = TrackSource.YOUTUBE,
                                youtubePlaylistId = pid,
                                youtubeUrl = "https://www.youtube.com/playlist?list=$pid"
                            )
                        }
                    }
                }
                tracks to playlists
            }
        }

    fun resolveAudioStreamUrlBlocking(
        videoId: String,
        quality: AudioQualityOption = AudioQualityOption.AUTO
    ): String {
        val now = System.currentTimeMillis()
        val cached = streamCache[videoId]
        if (cached != null && cached.expiresAtMs > now) {
            return cached.url
        }

        ensureInit()
        val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        val audioStreams: List<AudioStream> = streamInfo.audioStreams
        val chosen = selectAudioStream(audioStreams, quality)
        val url = chosen?.content
            ?: streamInfo.videoStreams.firstOrNull { !it.content.isNullOrBlank() }?.content
            ?: error("No playable audio stream found for $videoId")

        streamCache[videoId] = CachedStreamUrl(url = url, expiresAtMs = now + TimeUnit.HOURS.toMillis(2))
        return url
    }

    private fun selectAudioStream(
        streams: List<AudioStream>,
        quality: AudioQualityOption
    ): AudioStream? {
        val valid = streams.filter { !it.content.isNullOrBlank() }
        if (valid.isEmpty()) return null

        val network = getNetworkStatus()
        return when (quality) {
            AudioQualityOption.HIGH -> valid.maxByOrNull { it.averageBitrate }
            AudioQualityOption.LOW -> valid.minByOrNull { it.averageBitrate.takeIf { b -> b > 0 } ?: Int.MAX_VALUE }
            AudioQualityOption.AUTO -> {
                if (network == NetworkStatus.MobileData) {
                    valid.filter { it.averageBitrate in 48..140 }
                        .maxByOrNull { it.averageBitrate }
                        ?: valid.minByOrNull { it.averageBitrate.takeIf { b -> b > 0 } ?: Int.MAX_VALUE }
                } else {
                    valid.maxByOrNull { it.averageBitrate }
                }
            }
        }
    }

    fun clearStreamCache() {
        streamCache.clear()
    }

    companion object {
        const val YT_SCHEME = "musicwiz"
        const val YT_HOST = "yt"

        fun ytVirtualUri(videoId: String): String = "$YT_SCHEME://$YT_HOST/$videoId"

        fun parseVirtualVideoId(uriString: String): String? {
            if (!uriString.startsWith("$YT_SCHEME://$YT_HOST/")) return null
            return uriString.removePrefix("$YT_SCHEME://$YT_HOST/").substringBefore("?").takeIf { it.isNotBlank() }
        }
    }
}
