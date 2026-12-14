package com.musicwiz.player.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.musicwiz.player.data.NetworkStatus
import com.musicwiz.player.model.AppSettings
import com.musicwiz.player.model.MusicPlaylist
import com.musicwiz.player.model.PlayerBackgroundStyle
import com.musicwiz.player.model.Track
import com.musicwiz.player.model.TrackSource
import com.musicwiz.player.playback.PlayerUiState
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/**
 * Ambient atmospheric backdrop so translucent glassmorphism cards retain depth and crisp contrast.
 */
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val glowTop = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
    val glowBottom = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.24f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
            .background(
                Brush.verticalGradient(
                    colors = listOf(glowTop, Color.Transparent, glowBottom)
                )
            )
    ) {
        content()
    }
}

/**
 * Frosted glass container with a luminous hairline border and strong text readability.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    tintAlpha: Float = 0.72f,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val topColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = tintAlpha)
    val bottomColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = (tintAlpha - 0.08f).coerceAtLeast(0.45f))
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.18f),
            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
            Color.White.copy(alpha = 0.06f)
        )
    )

    Column(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
            .border(BorderStroke(1.dp, borderBrush), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content
    )
}

@Composable
fun AnimatedLikeButton(
    isLiked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp
) {
    val heartScale = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(isLiked) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        if (isLiked) {
            heartScale.snapTo(0.75f)
            heartScale.animateTo(
                targetValue = 1.28f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
            heartScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        } else {
            heartScale.animateTo(
                targetValue = 0.88f,
                animationSpec = tween(110, easing = FastOutSlowInEasing)
            )
            heartScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            )
        }
    }

    val tint by animateColorAsState(
        targetValue = if (isLiked) Color(0xFFD978A8) else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "likeTint"
    )

    IconButton(onClick = onToggle, modifier = modifier) {
        AnimatedContent(
            targetState = isLiked,
            transitionSpec = {
                (scaleIn(
                    initialScale = 0.7f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                ) + fadeIn(tween(150))) togetherWith (scaleOut(
                    targetScale = 0.7f,
                    animationSpec = tween(120)
                ) + fadeOut(tween(120)))
            },
            label = "likeIcon"
        ) { liked ->
            Icon(
                imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (liked) "Remove from Liked Songs" else "Add to Liked Songs",
                tint = tint,
                modifier = Modifier
                    .size(iconSize)
                    .scale(heartScale.value)
            )
        }
    }
}

@Composable
fun TrackArtwork(
    artworkUri: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    iconSize: Dp = 24.dp
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
            modifier = Modifier.size(iconSize)
        )
        if (!artworkUri.isNullOrBlank()) {
            AsyncImage(
                model = artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun SourceBadge(source: TrackSource, modifier: Modifier = Modifier) {
    val isYt = source == TrackSource.YOUTUBE
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = if (isYt) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
        }
    ) {
        Text(
            text = if (isYt) "YT" else "LOCAL",
            style = MaterialTheme.typography.labelMedium,
            color = if (isYt) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    playlists: List<MusicPlaylist>,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: (String) -> Unit,
    onToggleLike: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }

    val rowContainer by animateColorAsState(
        targetValue = if (isCurrent) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f)
        },
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "trackRowBg"
    )

    val rowBorder = if (isCurrent) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    } else {
        Color.White.copy(alpha = 0.06f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(rowContainer)
            .border(1.dp, rowBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            TrackArtwork(
                artworkUri = track.artworkUri,
                modifier = Modifier.size(52.dp),
                cornerRadius = 10.dp
            )
            if (isCurrent && isPlaying) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = "Playing",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SourceBadge(track.source)
                Text(
                    text = buildString {
                        append(track.artist)
                        if (track.durationMs > 0) {
                            append(" • ")
                            append(formatDuration(track.durationMs))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        AnimatedLikeButton(
            isLiked = track.isLiked,
            onToggle = onToggleLike
        )

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Play next") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to queue") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to playlist") },
                    leadingIcon = { Icon(Icons.Rounded.Add, null) },
                    onClick = {
                        menuExpanded = false
                        showPlaylistPicker = true
                    }
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Text(
                            "Delete permanently",
                            color = MaterialTheme.colorScheme.error
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.DeleteForever,
                            null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onRequestDelete()
                    }
                )
            }
        }
    }

    if (showPlaylistPicker) {
        val editable = playlists.filter { !it.isReadOnlySync }
        AlertDialog(
            onDismissRequest = { showPlaylistPicker = false },
            title = { Text("Add to playlist") },
            text = {
                if (editable.isEmpty()) {
                    Text("No custom playlists yet. Create one in the Playlists tab.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        editable.forEach { pl ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onAddToPlaylist(pl.id)
                                        showPlaylistPicker = false
                                    },
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = "${pl.name} (${pl.tracks.size})",
                                    modifier = Modifier.padding(12.dp),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistPicker = false }) { Text("Close") }
            }
        )
    }
}

@Composable
fun MiniPlayerBar(
    playerState: PlayerUiState,
    swipeToSkipEnabled: Boolean,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onStopAndDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playerState.currentTrack ?: return
    val progress = if (playerState.durationMs > 0L) {
        (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val scope = rememberCoroutineScope()
    val offsetY = remember { Animatable(0f) }
    val offsetX = remember { Animatable(0f) }
    var dragAxisLocked by remember { mutableStateOf<Int?>(null) } // 1=horizontal, 2=vertical

    val dragAlpha = if (offsetY.value > 0f) {
        (1f - (offsetY.value / 220f)).coerceIn(0.35f, 1f)
    } else 1f

    val glassBrush = Brush.verticalGradient(
        listOf(
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.84f),
            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f)
        )
    )
    val glassBorder = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = 0.22f),
            MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
            Color.White.copy(alpha = 0.08f)
        )
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
            .alpha(dragAlpha)
            .clip(RoundedCornerShape(18.dp))
            .background(glassBrush)
            .border(1.dp, glassBorder, RoundedCornerShape(18.dp))
            .pointerInput(swipeToSkipEnabled, track.id) {
                detectDragGestures(
                    onDragStart = { dragAxisLocked = null },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val axis = dragAxisLocked ?: run {
                            val chosen = if (abs(dragAmount.y) > abs(dragAmount.x)) 2 else 1
                            dragAxisLocked = chosen
                            chosen
                        }
                        scope.launch {
                            if (axis == 2) {
                                // Push UP to open main player; pull DOWN to stop song
                                val nextY = (offsetY.value + dragAmount.y).coerceIn(-120f, 260f)
                                offsetY.snapTo(nextY)
                            } else if (swipeToSkipEnabled) {
                                val nextX = (offsetX.value + dragAmount.x).coerceIn(-180f, 180f)
                                offsetX.snapTo(nextX)
                            }
                        }
                    },
                    onDragEnd = {
                        scope.launch {
                            when (dragAxisLocked) {
                                2 -> {
                                    when {
                                        offsetY.value < -52f -> {
                                            onExpand()
                                            offsetY.animateTo(
                                                0f,
                                                spring(stiffness = Spring.StiffnessMediumLow)
                                            )
                                        }
                                        offsetY.value > 100f -> {
                                            offsetY.animateTo(
                                                targetValue = 280f,
                                                animationSpec = tween(180, easing = FastOutSlowInEasing)
                                            )
                                            onStopAndDismiss()
                                            offsetY.snapTo(0f)
                                        }
                                        else -> {
                                            offsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMedium
                                                )
                                            )
                                        }
                                    }
                                }
                                1 -> {
                                    if (swipeToSkipEnabled && offsetX.value > 95f) onPrevious()
                                    else if (swipeToSkipEnabled && offsetX.value < -95f) onNext()
                                    offsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                            }
                            dragAxisLocked = null
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            offsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                            offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                            dragAxisLocked = null
                        }
                    }
                )
            }
            .clickable(onClick = onExpand),
        color = Color.Transparent,
        tonalElevation = 0.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackArtwork(
                    artworkUri = track.artworkUri,
                    modifier = Modifier.size(44.dp),
                    cornerRadius = 10.dp,
                    iconSize = 20.dp
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (playerState.isRestoredIdle) {
                            "${track.artist} • Last played"
                        } else {
                            track.artist
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onPrevious) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous")
                }
                FilledIconButton(
                    onClick = onTogglePlayPause,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    if (playerState.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play or Pause"
                        )
                    }
                }
                IconButton(onClick = onNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next")
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }
    }
}

@Composable
fun FullPlayerOverlay(
    visible: Boolean,
    playerState: PlayerUiState,
    settings: AppSettings,
    playlists: List<MusicPlaylist>,
    likedIds: Set<String>,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Int) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (String) -> Unit,
    onSkipToQueueIndex: (Int) -> Unit,
    onRequestDelete: (Track) -> Unit
) {
    val scope = rememberCoroutineScope()
    val dragOffsetY = remember { Animatable(0f) }
    var dismissedByDrag by remember { mutableStateOf(false) }
    var containerHeightPx by remember { mutableFloatStateOf(2000f) }

    LaunchedEffect(visible) {
        if (visible) {
            dismissedByDrag = false
            dragOffsetY.snapTo(0f)
        }
    }

    BackHandler(enabled = visible) {
        dismissedByDrag = false
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible && playerState.currentTrack != null,
        enter = slideInVertically(
            initialOffsetY = { fullHeight -> fullHeight },
            animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)),
        exit = if (dismissedByDrag) {
            // Already animated off-screen via dragOffsetY — never snap back to 0!
            fadeOut(animationSpec = tween(durationMillis = 40))
        } else {
            slideOutVertically(
                targetOffsetY = { fullHeight -> fullHeight },
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
        }
    ) {
        val track = playerState.currentTrack ?: return@AnimatedVisibility
        val isTrackLiked = track.id in likedIds
        var showQueue by remember { mutableStateOf(false) }

        val artworkScale by animateFloatAsState(
            targetValue = if (playerState.isPlaying) 1f else 0.94f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "artworkScale"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { sz ->
                    if (sz.height > 0) containerHeightPx = sz.height.toFloat()
                }
                .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                dragOffsetY.snapTo(next)
                            }
                        },
                        onDragEnd = {
                            scope.launch {
                                if (dragOffsetY.value > 180f) {
                                    dismissedByDrag = true
                                    dragOffsetY.animateTo(
                                        targetValue = containerHeightPx,
                                        animationSpec = tween(220, easing = FastOutSlowInEasing)
                                    )
                                    onDismiss()
                                } else {
                                    dragOffsetY.animateTo(
                                        0f,
                                        spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                dragOffsetY.animateTo(
                                    0f,
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    )
                }
        ) {
            if (settings.playerBackgroundStyle == PlayerBackgroundStyle.BLUR && !track.artworkUri.isNullOrBlank()) {
                AsyncImage(
                    model = track.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(48.dp)
                        .alpha(0.24f)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(
                                    alpha = if (settings.playerBackgroundStyle == PlayerBackgroundStyle.FOLLOW_THEME) 0.16f else 0.52f
                                ),
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = {
                        dismissedByDrag = false
                        onDismiss()
                    }) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Collapse")
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (track.source == TrackSource.YOUTUBE) "Streaming from YouTube" else "Local Library",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (track.album.isNotBlank()) {
                            Text(
                                text = track.album,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row {
                        IconButton(onClick = { showQueue = !showQueue }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = "Queue",
                                tint = if (showQueue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { onRequestDelete(track) }) {
                            Icon(
                                Icons.Rounded.DeleteForever,
                                contentDescription = "Delete song permanently",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = showQueue,
                    transitionSpec = {
                        fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(180, easing = FastOutSlowInEasing))
                    },
                    modifier = Modifier.weight(1f),
                    label = "playerQueueSwitch"
                ) { showingQueue ->
                    if (showingQueue) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Up Next (${playerState.queue.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(8.dp))
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(playerState.queue) { idx, qTrack ->
                                    TrackRow(
                                        track = qTrack.copy(isLiked = qTrack.id in likedIds),
                                        isCurrent = idx == playerState.currentIndex,
                                        isPlaying = playerState.isPlaying,
                                        playlists = playlists,
                                        onClick = { onSkipToQueueIndex(idx) },
                                        onPlayNext = {},
                                        onAddToQueue = {},
                                        onAddToPlaylist = {},
                                        onToggleLike = { onToggleLike(qTrack.id) },
                                        onRequestDelete = { onRequestDelete(qTrack) }
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(Modifier.weight(0.5f))

                            TrackArtwork(
                                artworkUri = track.artworkUri,
                                modifier = Modifier
                                    .size(276.dp)
                                    .scale(artworkScale)
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.16f),
                                        RoundedCornerShape(24.dp)
                                    ),
                                cornerRadius = 24.dp,
                                iconSize = 72.dp
                            )

                            Spacer(Modifier.weight(0.5f))

                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 22.dp,
                                tintAlpha = 0.62f
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                SourceBadge(track.source)
                                                Text(
                                                    text = track.artist,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        AnimatedLikeButton(
                                            isLiked = isTrackLiked,
                                            onToggle = { onToggleLike(track.id) },
                                            iconSize = 28.dp
                                        )
                                    }

                                    Spacer(Modifier.height(10.dp))

                                    val duration = playerState.durationMs.coerceAtLeast(1L)
                                    var slidingPos by remember(track.id) { mutableStateOf<Float?>(null) }
                                    val displayPos = slidingPos?.toLong() ?: playerState.positionMs

                                    Slider(
                                        value = displayPos.toFloat().coerceIn(0f, duration.toFloat()),
                                        onValueChange = { slidingPos = it },
                                        onValueChangeFinished = {
                                            slidingPos?.let { onSeekTo(it.toLong()) }
                                            slidingPos = null
                                        },
                                        valueRange = 0f..duration.toFloat(),
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.primary,
                                            activeTrackColor = MaterialTheme.colorScheme.primary,
                                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                        )
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = formatDuration(displayPos),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = formatDuration(playerState.durationMs),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Spacer(Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(onClick = onToggleShuffle) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shuffle,
                                                contentDescription = "Shuffle",
                                                tint = if (playerState.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = onPrevious, modifier = Modifier.size(50.dp)) {
                                            Icon(
                                                imageVector = Icons.Rounded.SkipPrevious,
                                                contentDescription = "Previous",
                                                modifier = Modifier.size(34.dp)
                                            )
                                        }
                                        FilledIconButton(
                                            onClick = onTogglePlayPause,
                                            modifier = Modifier.size(68.dp),
                                            shape = CircleShape,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            )
                                        ) {
                                            if (playerState.isBuffering) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(28.dp),
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = "Play/Pause",
                                                    modifier = Modifier.size(36.dp)
                                                )
                                            }
                                        }
                                        IconButton(onClick = onNext, modifier = Modifier.size(50.dp)) {
                                            Icon(
                                                imageVector = Icons.Rounded.SkipNext,
                                                contentDescription = "Next",
                                                modifier = Modifier.size(34.dp)
                                            )
                                        }
                                        IconButton(onClick = onCycleRepeat) {
                                            val icon = if (playerState.repeatMode == Player.REPEAT_MODE_ONE) {
                                                Icons.Rounded.RepeatOne
                                            } else {
                                                Icons.Rounded.Repeat
                                            }
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = "Repeat",
                                                tint = if (playerState.repeatMode != Player.REPEAT_MODE_OFF) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }

                                    Spacer(Modifier.height(6.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(onClick = { onSeekBy(-settings.seekIncrementSec) }) {
                                            Icon(Icons.Rounded.Replay10, null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("-${settings.seekIncrementSec}s")
                                        }
                                        TextButton(onClick = { onSeekBy(settings.seekIncrementSec) }) {
                                            Text("+${settings.seekIncrementSec}s")
                                            Spacer(Modifier.width(4.dp))
                                            Icon(Icons.Rounded.Forward10, null, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun YoutubePlaylistImportDialog(
    isLoading: Boolean,
    networkStatus: NetworkStatus,
    onDismiss: () -> Unit,
    onImport: (String, Boolean) -> Unit
) {
    var input by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        title = { Text("YouTube Playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (networkStatus == NetworkStatus.Offline) Icons.Rounded.CloudQueue else Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = if (networkStatus == NetworkStatus.Offline) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = when (networkStatus) {
                            NetworkStatus.Wifi -> "Connected via Wi-Fi"
                            NetworkStatus.MobileData -> "Connected via Mobile Data"
                            NetworkStatus.Offline -> "Offline — connect to Wi-Fi or Mobile Data"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("YouTube or YT Music Playlist URL / ID") },
                    placeholder = { Text("https://youtube.com/playlist?list=PL...") },
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Paste any public YouTube / YouTube Music playlist link or ID (PL..., OLAK5uy_...).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { onImport(input, false) },
                    enabled = !isLoading && input.isNotBlank()
                ) {
                    Text("Load Playlist")
                }
                Button(
                    onClick = { onImport(input, true) },
                    enabled = !isLoading && input.isNotBlank()
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Loading...")
                    } else {
                        Text("Play Playlist")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLoading) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ConfirmPermanentDeleteDialog(
    track: Track,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Rounded.DeleteForever,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text("Delete permanently?") },
        text = {
            Text(
                if (track.source == TrackSource.LOCAL) {
                    "\"${track.title}\" will be permanently deleted from your device storage and removed from MusicWiz."
                } else {
                    "\"${track.title}\" will be permanently removed from your MusicWiz playlists and history."
                }
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
