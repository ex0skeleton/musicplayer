package com.musicwiz.player

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.musicwiz.player.model.OuterTab
import com.musicwiz.player.model.Track
import com.musicwiz.player.model.TrackSource
import com.musicwiz.player.ui.MainViewModel
import com.musicwiz.player.ui.components.ConfirmPermanentDeleteDialog
import com.musicwiz.player.ui.components.FullPlayerOverlay
import com.musicwiz.player.ui.components.GlassBackdrop
import com.musicwiz.player.ui.components.MiniPlayerBar
import com.musicwiz.player.ui.components.YoutubePlaylistImportDialog
import com.musicwiz.player.ui.screens.AlbumsScreen
import com.musicwiz.player.ui.screens.ArtistsScreen
import com.musicwiz.player.ui.screens.FoldersScreen
import com.musicwiz.player.ui.screens.HomeScreen
import com.musicwiz.player.ui.screens.LibraryScreen
import com.musicwiz.player.ui.screens.MusicWizMainTopBar
import com.musicwiz.player.ui.screens.PlaylistsScreen
import com.musicwiz.player.ui.screens.SearchScreen
import com.musicwiz.player.ui.screens.SettingsDetailScreen
import com.musicwiz.player.ui.screens.SettingsHomeScreen
import com.musicwiz.player.ui.screens.SongsScreen
import com.musicwiz.player.ui.screens.TrackCollectionDetailScreen
import kotlinx.coroutines.launch

@Composable
fun MusicWizApp(
    viewModel: MainViewModel,
    openPlayerInitially: Boolean,
    sharedYoutubeText: String?,
    onConsumeSharedText: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsState()
    val allSongs by viewModel.sortedAllSongs.collectAsState()
    val quickPicks by viewModel.quickPicks.collectAsState()
    val likedSongs by viewModel.likedSongs.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val likedIds by viewModel.likedTrackIds.collectAsState()
    val recentHistory by viewModel.recentHistory.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val isImportingYoutube by viewModel.isImportingYoutube.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    val searchState by viewModel.searchState.collectAsState()
    val networkStatus by viewModel.networkStatus.collectAsState()
    val hasAudioPerm by viewModel.hasAudioPerm.collectAsState()
    val hasSilentDeletePerm by viewModel.hasSilentDeletePerm.collectAsState()
    val pendingPermDelete by viewModel.pendingPermissionDelete.collectAsState()

    val backStack = rememberNavBackStack(MainRoute)
    val enabledTabs = remember(settings.enabledTabCodes) {
        OuterTab.decodeTabs(settings.enabledTabCodes)
    }
    var selectedTabRoute by rememberSaveable {
        mutableStateOf(settings.defaultOpenTabRoute)
    }
    val currentTab = enabledTabs.find { it.route == selectedTabRoute } ?: enabledTabs.first()

    var showFullPlayer by rememberSaveable { mutableStateOf(openPlayerInitially) }
    var showYoutubeImportDialog by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteDialogTrack by remember { mutableStateOf<Track?>(null) }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.reloadLibraryAndPlaylists(showFeedback = false)
    }

    val intentSenderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.clearPendingPermissionDelete(result.resultCode == Activity.RESULT_OK)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val jsonText = viewModel.exportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(jsonText.toByteArray(Charsets.UTF_8))
                }
                snackbarHostState.showSnackbar("Backup saved")
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (!raw.isNullOrBlank()) {
                    viewModel.restoreBackupJson(raw)
                }
            }
        }
    }

    val requestAudioAndNotifPerms: () -> Unit = {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                    add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }
        }
        audioPermLauncher.launch(perms.toTypedArray())
    }

    val openAllFilesAccessSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            runCatching { context.startActivity(intent) }.onFailure {
                context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            requestAudioAndNotifPerms()
        }
    }

    LaunchedEffect(Unit) {
        requestAudioAndNotifPerms()
    }

    // Automatically reload local tracks & playlists whenever app resumes/reopens
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.reloadLibraryAndPlaylists(showFeedback = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(sharedYoutubeText) {
        val text = sharedYoutubeText?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        viewModel.importAndPlayYoutubePlaylist(text, autoPlay = true)
        onConsumeSharedText()
    }

    LaunchedEffect(Unit) {
        viewModel.playbackController.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(pendingPermDelete) {
        val pending = pendingPermDelete ?: return@LaunchedEffect
        val sender = pending.intentSender
        if (sender != null) {
            intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        transitionSpec = {
            (slideInHorizontally(
                initialOffsetX = { it },
                animationSpec = tween(300, easing = FastOutSlowInEasing)
            ) + fadeIn(tween(220, easing = FastOutSlowInEasing))) togetherWith
                (slideOutHorizontally(
                    targetOffsetX = { -it / 4 },
                    animationSpec = tween(280, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(200)))
        },
        popTransitionSpec = {
            (slideInHorizontally(
                initialOffsetX = { -it / 4 },
                animationSpec = tween(280, easing = FastOutSlowInEasing)
            ) + fadeIn(tween(220, easing = FastOutSlowInEasing))) togetherWith
                (slideOutHorizontally(
                    targetOffsetX = { it },
                    animationSpec = tween(280, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(200)))
        },
        predictivePopTransitionSpec = { _ ->
            (slideInHorizontally(
                initialOffsetX = { -it / 4 },
                animationSpec = tween(280, easing = FastOutSlowInEasing)
            ) + fadeIn(tween(220, easing = FastOutSlowInEasing))) togetherWith
                (slideOutHorizontally(
                    targetOffsetX = { it },
                    animationSpec = tween(280, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(200)))
        },
        entryProvider = entryProvider {
            entry<MainRoute> {
                GlassBackdrop {
                    NavigationSuiteScaffold(
                        navigationSuiteItems = {
                            enabledTabs.forEach { tab ->
                                item(
                                    selected = currentTab == tab,
                                    onClick = { selectedTabRoute = tab.route },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = if (settings.slimNavBar) null else {
                                        {
                                            Text(
                                                text = tab.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                )
                            }
                        },
                        navigationSuiteColors = NavigationSuiteDefaults.colors(
                            navigationBarContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.86f),
                            navigationRailContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.86f)
                        ),
                        containerColor = Color.Transparent
                    ) {
                        Scaffold(
                            containerColor = Color.Transparent,
                            topBar = {
                            MusicWizMainTopBar(
                                title = if (currentTab == OuterTab.HOME) "MusicWiz" else currentTab.label,
                                showLogo = currentTab == OuterTab.HOME,
                                isReloading = isScanning,
                                onSearchClick = { backStack.add(SearchRoute) },
                                onReloadClick = { viewModel.reloadLibraryAndPlaylists(showFeedback = true) },
                                onSettingsClick = { backStack.add(SettingsRoute) }
                            )
                        },
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            AnimatedVisibility(
                                visible = playerState.currentTrack != null,
                                enter = slideInVertically(
                                    initialOffsetY = { it },
                                    animationSpec = tween(280, easing = FastOutSlowInEasing)
                                ) + fadeIn(tween(220)),
                                exit = slideOutVertically(
                                    targetOffsetY = { it },
                                    animationSpec = tween(240, easing = FastOutSlowInEasing)
                                ) + fadeOut(tween(180))
                            ) {
                                MiniPlayerBar(
                                    playerState = playerState,
                                    swipeToSkipEnabled = settings.swipeToSkip,
                                    onExpand = { showFullPlayer = true },
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onPrevious = viewModel::skipPrevious,
                                    onNext = viewModel::skipNext,
                                    onStopAndDismiss = {
                                        showFullPlayer = false
                                        viewModel.stopAndHideMiniPlayer()
                                    }
                                )
                            }
                        },
                        contentWindowInsets = WindowInsets(0, 0, 0, 0)
                    ) { innerPadding ->
                        when (currentTab) {
                            OuterTab.HOME -> HomeScreen(
                                allSongs = allSongs,
                                quickPicks = quickPicks,
                                recentHistory = recentHistory,
                                playlists = playlists,
                                playerState = playerState,
                                networkStatus = networkStatus,
                                hasAudioPerm = hasAudioPerm,
                                hasSilentDeletePerm = hasSilentDeletePerm,
                                isImportingYoutube = isImportingYoutube,
                                contentPadding = innerPadding,
                                onRequestAudioPerm = requestAudioAndNotifPerms,
                                onRequestSilentDeletePerm = openAllFilesAccessSettings,
                                onLoadYoutubePlaylist = { url ->
                                    viewModel.importAndPlayYoutubePlaylist(url, autoPlay = false)
                                },
                                onPlayYoutubePlaylist = { url ->
                                    viewModel.importAndPlayYoutubePlaylist(url, autoPlay = true)
                                },
                                onPlayTracks = viewModel::playTracks,
                                onOpenPlaylist = { id -> backStack.add(PlaylistDetailRoute(id)) },
                                onPlayNext = viewModel::playNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = viewModel::addTrackToPlaylist,
                                onToggleLike = viewModel::toggleLike,
                                onRequestDelete = { t -> pendingDeleteDialogTrack = t }
                            )
                            OuterTab.SONGS -> SongsScreen(
                                songs = allSongs,
                                sortOrder = sortOrder,
                                isScanning = isScanning,
                                playerState = playerState,
                                playlists = playlists,
                                contentPadding = innerPadding,
                                onSortChange = viewModel::setSortOrder,
                                onRescan = viewModel::refreshLocalLibrary,
                                onPlayTracks = viewModel::playTracks,
                                onShufflePlay = viewModel::shufflePlay,
                                onPlayNext = viewModel::playNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = viewModel::addTrackToPlaylist,
                                onToggleLike = viewModel::toggleLike,
                                onRequestDelete = { t -> pendingDeleteDialogTrack = t }
                            )
                            OuterTab.FOLDERS -> FoldersScreen(
                                folders = folders,
                                contentPadding = innerPadding,
                                onOpenFolder = { path -> backStack.add(FolderDetailRoute(path)) }
                            )
                            OuterTab.ARTISTS -> ArtistsScreen(
                                artists = artists,
                                contentPadding = innerPadding,
                                onOpenArtist = { name -> backStack.add(ArtistDetailRoute(name)) }
                            )
                            OuterTab.ALBUMS -> AlbumsScreen(
                                albums = albums,
                                contentPadding = innerPadding,
                                onOpenAlbum = { name -> backStack.add(AlbumDetailRoute(name)) }
                            )
                            OuterTab.PLAYLISTS -> PlaylistsScreen(
                                playlists = playlists,
                                contentPadding = innerPadding,
                                onOpenPlaylist = { id -> backStack.add(PlaylistDetailRoute(id)) },
                                onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                                onOpenYoutubeImportDialog = { showYoutubeImportDialog = true },
                                onRefreshYoutubePlaylist = { url ->
                                    viewModel.importAndPlayYoutubePlaylist(url, autoPlay = false)
                                }
                            )
                            OuterTab.LIBRARY -> LibraryScreen(
                                allSongs = allSongs,
                                playlists = playlists,
                                artists = artists,
                                albums = albums,
                                folders = folders,
                                likedCount = likedIds.size,
                                historyCount = recentHistory.size,
                                playerState = playerState,
                                contentPadding = innerPadding,
                                onOpenLikedSongs = { backStack.add(LikedSongsRoute) },
                                onOpenPlaylist = { id -> backStack.add(PlaylistDetailRoute(id)) },
                                onOpenArtist = { name -> backStack.add(ArtistDetailRoute(name)) },
                                onOpenAlbum = { name -> backStack.add(AlbumDetailRoute(name)) },
                                onOpenFolder = { path -> backStack.add(FolderDetailRoute(path)) },
                                onOpenHistory = { backStack.add(HistoryRoute) },
                                onPlayTracks = viewModel::playTracks,
                                onPlayNext = viewModel::playNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = viewModel::addTrackToPlaylist,
                                onToggleLike = viewModel::toggleLike,
                                onRequestDelete = { t -> pendingDeleteDialogTrack = t }
                            )
                        }
                    }
                }
                }
            }

            entry<SearchRoute> {
                SearchScreen(
                    searchState = searchState,
                    searchHistory = searchHistory,
                    playlists = playlists,
                    playerState = playerState,
                    onBack = { backStack.removeLastOrNull() },
                    onQueryChange = viewModel::updateSearchQuery,
                    onSubmitSearch = viewModel::submitSearch,
                    onImportYoutubePlaylist = { url ->
                        viewModel.importAndPlayYoutubePlaylist(url, autoPlay = true) { res ->
                            res.getOrNull()?.let { pl -> backStack.add(PlaylistDetailRoute(pl.id)) }
                        }
                    },
                    onPlayTracks = viewModel::playTracks,
                    onPlayNext = viewModel::playNext,
                    onAddToQueue = viewModel::addToQueue,
                    onAddToPlaylist = viewModel::addTrackToPlaylist,
                    onToggleLike = viewModel::toggleLike,
                    onRequestDelete = { t -> pendingDeleteDialogTrack = t }
                )
            }

            entry<LikedSongsRoute> {
                TrackCollectionDetailScreen(
                    title = "Liked Songs",
                    subtitle = "${likedSongs.size} favourite tracks",
                    artworkUri = likedSongs.firstOrNull()?.artworkUri,
                    tracks = likedSongs,
                    playlists = playlists,
                    playerState = playerState,
                    onBack = { backStack.removeLastOrNull() },
                    onPlayTracks = viewModel::playTracks,
                    onShufflePlay = viewModel::shufflePlay,
                    onPlayNext = viewModel::playNext,
                    onAddToQueue = viewModel::addToQueue,
                    onAddToPlaylist = viewModel::addTrackToPlaylist,
                    onToggleLike = viewModel::toggleLike,
                    onRequestDelete = { t -> pendingDeleteDialogTrack = t }
                )
            }

            entry<HistoryRoute> {
                TrackCollectionDetailScreen(
                    title = "Listening History",
                    subtitle = "${recentHistory.size} recently played tracks",
                    artworkUri = recentHistory.firstOrNull()?.artworkUri,
                    tracks = recentHistory,
                    playlists = playlists,
                    playerState = playerState,
                    onBack = { backStack.removeLastOrNull() },
                    onPlayTracks = viewModel::playTracks,
                    onShufflePlay = viewModel::shufflePlay,
                    onPlayNext = viewModel::playNext,
                    onAddToQueue = viewModel::addToQueue,
                    onAddToPlaylist = viewModel::addTrackToPlaylist,
                    onToggleLike = viewModel::toggleLike,
                    onRequestDelete = { t -> pendingDeleteDialogTrack = t }
                )
            }

            entry<PlaylistDetailRoute> { key ->
                val pl = playlists.find { it.id == key.playlistId }
                TrackCollectionDetailScreen(
                    title = pl?.name ?: "Playlist",
                    subtitle = pl?.description?.ifBlank { "${pl.tracks.size} tracks" } ?: "0 tracks",
                    artworkUri = pl?.artworkUri,
                    tracks = pl?.tracks.orEmpty(),
                    playlists = playlists,
                    playerState = playerState,
                    showRefreshYoutube = pl?.source == TrackSource.YOUTUBE && !pl.youtubeUrl.isNullOrBlank(),
                    showDeletePlaylist = pl != null,
                    onBack = { backStack.removeLastOrNull() },
                    onRefreshYoutube = {
                        pl?.youtubeUrl?.let { viewModel.importAndPlayYoutubePlaylist(it, autoPlay = false) }
                    },
                    onDeletePlaylist = {
                        pl?.let {
                            viewModel.deletePlaylist(it.id)
                            backStack.removeLastOrNull()
                        }
                    },
                    onPlayTracks = viewModel::playTracks,
                    onShufflePlay = viewModel::shufflePlay,
                    onPlayNext = viewModel::playNext,
                    onAddToQueue = viewModel::addToQueue,
                    onAddToPlaylist = viewModel::addTrackToPlaylist,
                    onToggleLike = viewModel::toggleLike,
                    onRequestDelete = { t -> pendingDeleteDialogTrack = t }
                )
            }

            entry<AlbumDetailRoute> { key ->
                val alb = albums.find { it.name == key.albumName }
                TrackCollectionDetailScreen(
                    title = key.albumName,
                    subtitle = "${alb?.artist ?: ""} • ${alb?.songCount ?: 0} songs",
                    artworkUri = alb?.artworkUri,
                    tracks = alb?.tracks.orEmpty(),
                    playlists = playlists,
                    playerState = playerState,
                    onBack = { backStack.removeLastOrNull() },
                    onPlayTracks = viewModel::playTracks,
                    onShufflePlay = viewModel::shufflePlay,
                    onPlayNext = viewModel::playNext,
                    onAddToQueue = viewModel::addToQueue,
                    onAddToPlaylist = viewModel::addTrackToPlaylist,
                    onToggleLike = viewModel::toggleLike,
                    onRequestDelete = { t -> pendingDeleteDialogTrack = t }
                )
            }

            entry<ArtistDetailRoute> { key ->
                val art = artists.find { it.name == key.artistName }
                TrackCollectionDetailScreen(
                    title = key.artistName,
                    subtitle = "${art?.songCount ?: 0} songs",
                    artworkUri = art?.artworkUri,
                    tracks = art?.tracks.orEmpty(),
                    playlists = playlists,
                    playerState = playerState,
                    onBack = { backStack.removeLastOrNull() },
                    onPlayTracks = viewModel::playTracks,
                    onShufflePlay = viewModel::shufflePlay,
                    onPlayNext = viewModel::playNext,
                    onAddToQueue = viewModel::addToQueue,
                    onAddToPlaylist = viewModel::addTrackToPlaylist,
                    onToggleLike = viewModel::toggleLike,
                    onRequestDelete = { t -> pendingDeleteDialogTrack = t }
                )
            }

            entry<FolderDetailRoute> { key ->
                val fld = folders.find { it.path == key.folderPath }
                TrackCollectionDetailScreen(
                    title = fld?.name ?: key.folderPath,
                    subtitle = "${fld?.songCount ?: 0} songs • ${key.folderPath}",
                    artworkUri = fld?.tracks?.firstOrNull()?.artworkUri,
                    tracks = fld?.tracks.orEmpty(),
                    playlists = playlists,
                    playerState = playerState,
                    onBack = { backStack.removeLastOrNull() },
                    onPlayTracks = viewModel::playTracks,
                    onShufflePlay = viewModel::shufflePlay,
                    onPlayNext = viewModel::playNext,
                    onAddToQueue = viewModel::addToQueue,
                    onAddToPlaylist = viewModel::addTrackToPlaylist,
                    onToggleLike = viewModel::toggleLike,
                    onRequestDelete = { t -> pendingDeleteDialogTrack = t }
                )
            }

            entry<SettingsRoute> {
                SettingsHomeScreen(
                    onBack = { backStack.removeLastOrNull() },
                    onOpenSection = { section -> backStack.add(SettingsSectionRoute(section)) }
                )
            }

            entry<SettingsSectionRoute> { key ->
                SettingsDetailScreen(
                    section = key.section,
                    settings = settings,
                    hasAudioPerm = hasAudioPerm,
                    hasSilentDeletePerm = hasSilentDeletePerm,
                    cacheBytes = viewModel.libraryRepository.getCacheDirectorySizeBytes(),
                    networkStatus = networkStatus,
                    onBack = { backStack.removeLastOrNull() },
                    onUpdateSettings = viewModel::updateSettings,
                    onRequestAudioPerm = requestAudioAndNotifPerms,
                    onRequestSilentDeletePerm = openAllFilesAccessSettings,
                    onRescanLocal = viewModel::refreshLocalLibrary,
                    onClearListenHistory = viewModel::clearListenHistory,
                    onClearSearchHistory = viewModel::clearSearchHistory,
                    onClearCache = viewModel::clearCaches,
                    onExportBackup = {
                        exportBackupLauncher.launch("MusicWiz_Backup_${System.currentTimeMillis()}.json")
                    },
                    onImportBackup = {
                        importBackupLauncher.launch(arrayOf("application/json", "*/*"))
                    }
                )
            }
        }
    )

    FullPlayerOverlay(
        visible = showFullPlayer && playerState.currentTrack != null,
        playerState = playerState,
        settings = settings,
        playlists = playlists,
        likedIds = likedIds,
        onDismiss = { showFullPlayer = false },
        onTogglePlayPause = viewModel::togglePlayPause,
        onPrevious = viewModel::skipPrevious,
        onNext = viewModel::skipNext,
        onSeekTo = viewModel::seekTo,
        onSeekBy = viewModel::seekBy,
        onToggleShuffle = viewModel::toggleShuffle,
        onCycleRepeat = viewModel::cycleRepeatMode,
        onToggleLike = viewModel::toggleLike,
        onSkipToQueueIndex = viewModel::skipToQueueIndex,
        onRequestDelete = { t -> pendingDeleteDialogTrack = t }
    )

    if (showYoutubeImportDialog) {
        YoutubePlaylistImportDialog(
            isLoading = isImportingYoutube,
            networkStatus = networkStatus,
            onDismiss = { showYoutubeImportDialog = false },
            onImport = { url, autoPlay ->
                viewModel.importAndPlayYoutubePlaylist(url, autoPlay = autoPlay) { res ->
                    if (res.isSuccess) showYoutubeImportDialog = false
                }
            }
        )
    }

    pendingDeleteDialogTrack?.let { target ->
        ConfirmPermanentDeleteDialog(
            track = target,
            onConfirm = {
                viewModel.deleteTrackPermanently(target)
                pendingDeleteDialogTrack = null
            },
            onDismiss = { pendingDeleteDialogTrack = null }
        )
    }
}
