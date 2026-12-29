package com.lunaria.musicplayer.ui.player

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.lunaria.musicplayer.R
import com.lunaria.musicplayer.domain.model.AudioTrack
import com.lunaria.musicplayer.lyrics.LyricsPreferences
import com.lunaria.musicplayer.lyrics.LyricsRepository
import com.lunaria.musicplayer.lyrics.LyricsResult
import com.lunaria.musicplayer.online.AudioDownloadManager
import com.lunaria.musicplayer.online.OnlineRepository
import com.lunaria.musicplayer.player.PlaybackManager
import com.lunaria.musicplayer.sync.PcOutputArtBadge
import com.lunaria.musicplayer.sync.PcRemoteManager
import com.lunaria.musicplayer.sync.PcRemoteToggleButton
import com.lunaria.musicplayer.ui.components.CosmicParticleEffect
import com.lunaria.musicplayer.ui.components.NeonVisualizer
import com.lunaria.musicplayer.ui.theme.BackgroundDark
import com.lunaria.musicplayer.ui.theme.CopyrightColor
import com.lunaria.musicplayer.ui.theme.MetallicMuted
import com.lunaria.musicplayer.ui.theme.MetallicText
import com.lunaria.musicplayer.ui.theme.PrimaryGlow
import com.lunaria.musicplayer.ui.theme.SecondaryAccent
import com.lunaria.musicplayer.ui.theme.SurfaceDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    onDismiss: () -> Unit,
    onNavigateToEqualizer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    var showDiscLyricsView by remember { mutableStateOf(false) }

    val currentTrack by PlaybackManager.currentTrack.collectAsState()
    val currentOnlineTrack by PlaybackManager.currentOnlineTrack.collectAsState()
    val onlineRepo = remember { OnlineRepository(context) }
    val savedOnlineTracks by onlineRepo.savedTracks.collectAsState(initial = emptyList())
    val coroutineScope = rememberCoroutineScope()

    val isPlaying by PlaybackManager.isPlaying.collectAsState()
    val currentPositionMs by PlaybackManager.currentPositionMs.collectAsState()
    val durationMs by PlaybackManager.durationMs.collectAsState()
    val isShuffle by PlaybackManager.isShuffle.collectAsState()
    val repeatMode by PlaybackManager.repeatMode.collectAsState()
    val localVolume by PlaybackManager.volume.collectAsState()
    val pcRemoteActive by PcRemoteManager.isActive.collectAsState()
    val remotePlayback by PcRemoteManager.remoteState.collectAsState()
    val activeDownloadVideoId by AudioDownloadManager.activeDownloadVideoId.collectAsState()
    val downloadStatusText by AudioDownloadManager.downloadStatusText.collectAsState()
    val downloadFeedback by AudioDownloadManager.feedbackEvent.collectAsState()

    LaunchedEffect(downloadFeedback?.id) {
        downloadFeedback?.let { event ->
            Toast.makeText(
                context,
                event.message,
                if (event.isError) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
            ).show()
            AudioDownloadManager.consumeFeedback()
        }
    }

    // Fetch and cache live lyrics whenever the active track or known duration changes
    var lyricsResult by remember { mutableStateOf(LyricsResult()) }
    var isLoadingLyrics by remember { mutableStateOf(false) }
    val lyricsPrefs = remember { LyricsPreferences(context) }
    var lyricsOffsetMs by remember { mutableStateOf(0L) }
    val lyricsTrackKey = currentOnlineTrack?.videoId
        ?: currentTrack?.let { "${it.id}|${it.title}|${it.artist}" }
        ?: ""
    val durationForLyrics = when {
        durationMs > 0L -> durationMs
        currentOnlineTrack != null && currentOnlineTrack!!.durationMs > 0L -> currentOnlineTrack!!.durationMs
        else -> currentTrack?.duration ?: 0L
    }
    val durationSec = durationForLyrics / 1000L

    LaunchedEffect(lyricsTrackKey) {
        lyricsOffsetMs = if (lyricsTrackKey.isNotBlank()) lyricsPrefs.offsetFor(lyricsTrackKey) else 0L
    }

    LaunchedEffect(
        currentTrack?.id,
        currentTrack?.title,
        currentTrack?.artist,
        currentOnlineTrack?.videoId,
        durationSec,
    ) {
        val track = currentTrack
        if (track == null || track.title.isBlank()) {
            lyricsResult = LyricsResult()
            isLoadingLyrics = false
        } else {
            isLoadingLyrics = true
            lyricsResult = LyricsRepository.getLyrics(
                rawTitle = track.title,
                rawArtist = track.artist,
                rawAlbum = track.album,
                durationMs = durationForLyrics,
                cacheKeyOverride = lyricsTrackKey.ifBlank { "${track.id}|${track.title}|${track.artist}" },
            )
            isLoadingLyrics = false
        }
    }

    // Intercept system back button when inside Disc & Lyrics View to return to Standard View
    BackHandler(enabled = showDiscLyricsView) {
        showDiscLyricsView = false
    }

    // Vertical swipe-down dismissal gestures
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val animatedOffsetY by animateFloatAsState(
        targetValue = if (isDragging) dragOffsetY else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "SwipeDismissY"
    )

    // Scrubbing state
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }

    val remoteTrack = remotePlayback?.track
    val effectiveTrack = if (pcRemoteActive && remoteTrack != null) {
        val art = remoteTrack.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { android.net.Uri.parse(it) }
        val durMs = (remoteTrack.duration * 1000).toLong().coerceAtLeast(1L)
        AudioTrack(
            id = (remoteTrack.videoId ?: remoteTrack.id).hashCode().toLong(),
            title = remoteTrack.title,
            artist = remoteTrack.artist,
            album = remoteTrack.album ?: "Desktop",
            duration = durMs,
            uri = android.net.Uri.EMPTY,
            albumArtUri = art,
            format = "STREAM",
            bitrate = "PC",
            sampleRate = "Desktop",
        )
    } else currentTrack ?: AudioTrack(
        id = 0,
        title = "Celestia Aurora",
        artist = "Lunaria Synth Orchestra",
        album = "Starlight Odyssey",
        duration = 240000,
        uri = android.net.Uri.EMPTY,
        format = "FLAC",
        bitrate = "320 kbps",
        sampleRate = "44.1 kHz"
    )

    val remoteIsPlaying = remotePlayback?.isPlaying == true
    val displayIsPlaying = if (pcRemoteActive) remoteIsPlaying else isPlaying
    val displayShuffle = if (pcRemoteActive) remotePlayback?.shuffle == true else isShuffle
    val displayRepeat = if (pcRemoteActive) {
        when (remotePlayback?.repeatMode) {
            "one" -> 2
            "all" -> 1
            else -> 0
        }
    } else repeatMode
    val displayVolume = if (pcRemoteActive) {
        (remotePlayback?.volume?.toFloat() ?: localVolume).coerceIn(0f, 1f)
    } else {
        localVolume
    }
    val maxDuration = when {
        pcRemoteActive && remoteTrack != null && remoteTrack.duration > 0 ->
            (remoteTrack.duration * 1000).toLong().coerceAtLeast(1L)
        durationMs > 0 -> durationMs
        else -> effectiveTrack.duration.coerceAtLeast(1L)
    }
    val basePositionMs = if (pcRemoteActive) {
        ((remotePlayback?.positionSec ?: 0.0) * 1000).toLong()
    } else {
        currentPositionMs
    }
    val currentPos = if (isScrubbing) (scrubPosition * maxDuration).toLong() else basePositionMs
    val progressFraction = (currentPos.toFloat() / maxDuration.toFloat()).coerceIn(0f, 1f)
    val isOnlineSaved = currentOnlineTrack != null &&
        savedOnlineTracks.any { it.videoId == currentOnlineTrack?.videoId }

    val onToggleOnlineBookmark: () -> Unit = {
        coroutineScope.launch {
            currentOnlineTrack?.let { track ->
                val isNowSaved = onlineRepo.toggleSaveTrack(track)
                Toast.makeText(
                    context,
                    if (isNowSaved) "Saved to Online Library" else "Removed from Saved",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .offset { IntOffset(0, animatedOffsetY.roundToInt()) }
            .alpha(1f - (animatedOffsetY / 900f).coerceIn(0f, 0.45f))
            .background(BackgroundDark)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        isDragging = true
                        dragOffsetY = 0f
                    },
                    onDragEnd = {
                        isDragging = false
                        if (dragOffsetY > 150f) {
                            onDismiss()
                        }
                        dragOffsetY = 0f
                    },
                    onDragCancel = {
                        isDragging = false
                        dragOffsetY = 0f
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (!change.isConsumed && (dragAmount > 0f || dragOffsetY > 0f)) {
                            dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                            if (dragOffsetY > 150f) {
                                change.consume()
                                isDragging = false
                                onDismiss()
                                dragOffsetY = 0f
                            }
                        }
                    }
                )
            }
    ) {
        // Celestial particle field background visible across the entire screen in both views
        CosmicParticleEffect(
            modifier = Modifier.fillMaxSize(),
            particleCount = 35
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Top Header Row: Dismiss arrow, screen title, menu icon (shared across both views)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = {
                        if (showDiscLyricsView) {
                            showDiscLyricsView = false
                        } else {
                            onDismiss()
                        }
                    },
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(SurfaceDark.copy(alpha = 0.8f))
                        .border(1.dp, PrimaryGlow.copy(alpha = 0.35f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Collapse",
                        tint = SecondaryAccent,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Text(
                    text = "NOW PLAYING",
                    color = MetallicText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )

                PcRemoteToggleButton()

                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(SurfaceDark.copy(alpha = 0.8f))
                            .border(1.dp, PrimaryGlow.copy(alpha = 0.35f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Options",
                            tint = SecondaryAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier
                            .background(SurfaceDark)
                            .border(1.dp, PrimaryGlow.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    ) {
                        DropdownMenuItem(
                            text = { Text("Song Info", color = MetallicText) },
                            onClick = {
                                showMenu = false
                                Toast.makeText(
                                    context,
                                    "${effectiveTrack.title}\n${effectiveTrack.artist} • ${effectiveTrack.album} (${effectiveTrack.format})",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Add to Playlist", color = MetallicText) },
                            onClick = {
                                showMenu = false
                                Toast.makeText(context, "Add to Playlist coming soon", Toast.LENGTH_SHORT).show()
                            }
                        )
                        if (currentOnlineTrack != null) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isOnlineSaved) "Remove from Saved" else "Save to Online Library",
                                        color = MetallicText
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onToggleOnlineBookmark()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (activeDownloadVideoId == currentOnlineTrack?.videoId) {
                                            downloadStatusText ?: "Downloading MP3..."
                                        } else {
                                            "Download MP3"
                                        },
                                        color = SecondaryAccent
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    currentOnlineTrack?.let { track ->
                                        Toast.makeText(context, downloadStatusText ?: "Extracting stream...", Toast.LENGTH_SHORT).show()
                                        AudioDownloadManager.startDownloadAsMp3(context, track)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = showDiscLyricsView,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                transitionSpec = {
                    (fadeIn(animationSpec = tween(360)) +
                        scaleIn(initialScale = 0.94f, animationSpec = tween(360)))
                        .togetherWith(
                            fadeOut(animationSpec = tween(260)) +
                                scaleOut(targetScale = 0.96f, animationSpec = tween(260))
                        )
                },
                label = "NowPlayingViewSwitch"
            ) { isDiscLyricsMode ->
                if (!isDiscLyricsMode) {
                    // ==========================================
                    // STANDARD NOW PLAYING VIEW
                    // ==========================================
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))

                        // 2. Massive Centered Album Artwork (clickable to enter Disc & Lyrics View)
                        Box(
                            modifier = Modifier.size(280.dp),
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .shadow(
                                        elevation = 28.dp,
                                        shape = RoundedCornerShape(28.dp),
                                        spotColor = PrimaryGlow,
                                        ambientColor = PrimaryGlow
                                    )
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(SurfaceDark)
                                    .border(
                                        width = 2.dp,
                                        brush = Brush.linearGradient(
                                            listOf(PrimaryGlow, SecondaryAccent)
                                        ),
                                        shape = RoundedCornerShape(28.dp)
                                    )
                                    .clickable { showDiscLyricsView = true },
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(effectiveTrack.albumArtUri ?: effectiveTrack.uri)
                                        .crossfade(true)
                                        .build(),
                                    placeholder = painterResource(id = R.drawable.ic_logo_lunaria),
                                    error = painterResource(id = R.drawable.ic_logo_lunaria),
                                    contentDescription = effectiveTrack.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            PcOutputArtBadge(
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(36.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // 3 & 4. Bounded Region between Artwork and Seek Bar:
                        // LED Visualizer anchored at bottom behind Song Title, Artist, and Utility Icons
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clipToBounds()
                        ) {
                            // Background Layer: Tall multi-color LED spectrum + subtle floor reflection
                            NeonVisualizer(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxSize()
                                    .padding(top = 6.dp),
                                barSpacing = 3.dp
                            )

                            // Foreground Layer: Track Title, Artist Subtitle & Utility Icons with readability polish
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 8.dp, bottom = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceEvenly
                            ) {
                                // Track Title & Artist/Album with dark Shadow for readability over bright peaks
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = effectiveTrack.title,
                                        color = Color.White,
                                        style = TextStyle(
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.5.sp,
                                            shadow = Shadow(
                                                color = Color.Black.copy(alpha = 0.92f),
                                                offset = Offset(0f, 2f),
                                                blurRadius = 14f
                                            )
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = "${effectiveTrack.artist} • ${effectiveTrack.album}",
                                        color = MetallicText.copy(alpha = 0.92f),
                                        style = TextStyle(
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            shadow = Shadow(
                                                color = Color.Black.copy(alpha = 0.92f),
                                                offset = Offset(0f, 2f),
                                                blurRadius = 12f
                                            )
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                // Utility Icons Row with soft dark translucent circular halos
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val iconHaloModifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(BackgroundDark.copy(alpha = 0.56f))
                                        .border(
                                            width = 0.75.dp,
                                            color = Color.White.copy(alpha = 0.08f),
                                            shape = CircleShape
                                        )

                                    IconButton(
                                        onClick = { PlaybackManager.toggleShuffle() },
                                        modifier = iconHaloModifier
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Shuffle,
                                            contentDescription = "Shuffle",
                                            tint = if (displayShuffle) SecondaryAccent else MetallicText.copy(alpha = 0.85f),
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = { PlaybackManager.cycleRepeatMode() },
                                        modifier = iconHaloModifier
                                    ) {
                                        Icon(
                                            imageVector = if (displayRepeat == 2) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                            contentDescription = when (displayRepeat) {
                                                2 -> "Repeat One (Loop single track)"
                                                1 -> "Repeat All (Loop album)"
                                                else -> "Repeat Off (Stop after album)"
                                            },
                                            tint = when (displayRepeat) {
                                                2 -> PrimaryGlow
                                                1 -> SecondaryAccent
                                                else -> MetallicText.copy(alpha = 0.55f)
                                            },
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            Toast.makeText(context, "Sleep Timer coming soon", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = iconHaloModifier
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Timer,
                                            contentDescription = "Sleep Timer",
                                            tint = MetallicText.copy(alpha = 0.85f),
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }

                                    if (currentOnlineTrack != null) {
                                        IconButton(
                                            onClick = onToggleOnlineBookmark,
                                            modifier = iconHaloModifier
                                        ) {
                                            Icon(
                                                imageVector = if (isOnlineSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                contentDescription = if (isOnlineSaved) "Remove from Saved" else "Save to Online Library",
                                                tint = if (isOnlineSaved) SecondaryAccent else MetallicText.copy(alpha = 0.85f),
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }

                                        val isTrackDownloading = activeDownloadVideoId == currentOnlineTrack?.videoId
                                        IconButton(
                                            onClick = {
                                                currentOnlineTrack?.let { track ->
                                                    Toast.makeText(context, downloadStatusText ?: "Downloading & converting to MP3...", Toast.LENGTH_SHORT).show()
                                                    AudioDownloadManager.startDownloadAsMp3(context, track)
                                                }
                                            },
                                            enabled = !isTrackDownloading,
                                            modifier = iconHaloModifier
                                        ) {
                                            if (isTrackDownloading) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    color = SecondaryAccent,
                                                    strokeWidth = 2.dp
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.Download,
                                                    contentDescription = "Download MP3",
                                                    tint = SecondaryAccent,
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
                                        }
                                    }

                                    IconButton(
                                        onClick = onNavigateToEqualizer,
                                        modifier = iconHaloModifier
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Equalizer,
                                            contentDescription = "Equalizer",
                                            tint = SecondaryAccent,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // 5. Thick Glowing Seekbar with Timestamps & Audio Format details
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                        ) {
                            Slider(
                                value = progressFraction,
                                onValueChange = { fraction ->
                                    isScrubbing = true
                                    scrubPosition = fraction
                                },
                                onValueChangeFinished = {
                                    val targetMs = (scrubPosition * maxDuration).toLong()
                                    PlaybackManager.seekTo(targetMs)
                                    isScrubbing = false
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = SecondaryAccent,
                                    activeTrackColor = SecondaryAccent,
                                    inactiveTrackColor = PrimaryGlow.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatTime(currentPos),
                                    color = SecondaryAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )

                                Text(
                                    text = "${effectiveTrack.sampleRate} • ${effectiveTrack.bitrate} • ${effectiveTrack.format}",
                                    color = CopyrightColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.5.sp
                                )

                                Text(
                                    text = formatTime(maxDuration),
                                    color = MetallicMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeDown,
                                    contentDescription = null,
                                    tint = MetallicMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Slider(
                                    value = displayVolume,
                                    onValueChange = { PlaybackManager.setMasterVolume(it) },
                                    colors = SliderDefaults.colors(
                                        thumbColor = SecondaryAccent,
                                        activeTrackColor = SecondaryAccent,
                                        inactiveTrackColor = PrimaryGlow.copy(alpha = 0.25f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = null,
                                    tint = MetallicMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // 6. Main Playback Controls
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { PlaybackManager.skipToPrevious() },
                                modifier = Modifier.size(46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipPrevious,
                                    contentDescription = "Previous",
                                    tint = MetallicText,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            IconButton(
                                onClick = { PlaybackManager.seekBackward(10000L) },
                                modifier = Modifier.size(46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Replay10,
                                    contentDescription = "Rewind 10 seconds",
                                    tint = MetallicMuted,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .shadow(
                                        elevation = 20.dp,
                                        shape = CircleShape,
                                        spotColor = PrimaryGlow,
                                        ambientColor = SecondaryAccent
                                    )
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(PrimaryGlow, SecondaryAccent)
                                        )
                                    )
                                    .clickable { PlaybackManager.togglePlayPause() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (displayIsPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (displayIsPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(38.dp)
                                )
                            }

                            IconButton(
                                onClick = { PlaybackManager.seekForward(10000L) },
                                modifier = Modifier.size(46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Forward10,
                                    contentDescription = "Forward 10 seconds",
                                    tint = MetallicMuted,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            IconButton(
                                onClick = { PlaybackManager.skipToNext() },
                                modifier = Modifier.size(46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "Next",
                                    tint = MetallicText,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                } else {
                    // ==========================================
                    // SPINNING VINYL DISC & TRANSPARENT LYRICS VIEW
                    // ==========================================
                    DiscAndLyricsView(
                        track = effectiveTrack,
                        isPlaying = displayIsPlaying,
                        isOnlineTrack = currentOnlineTrack != null,
                        isOnlineSaved = isOnlineSaved,
                        onToggleBookmark = onToggleOnlineBookmark,
                        lyricsResult = lyricsResult,
                        isLoadingLyrics = isLoadingLyrics,
                        currentPosMs = currentPos,
                        lyricsOffsetMs = lyricsOffsetMs,
                        onNudgeLyrics = { delta ->
                            coroutineScope.launch {
                                lyricsOffsetMs = lyricsPrefs.nudge(lyricsTrackKey, delta)
                            }
                        },
                        maxDurationMs = maxDuration,
                        progressFraction = progressFraction,
                        onScrubChange = { fraction ->
                            isScrubbing = true
                            scrubPosition = fraction
                        },
                        onScrubFinished = {
                            val targetMs = (scrubPosition * maxDuration).toLong()
                            PlaybackManager.seekTo(targetMs)
                            isScrubbing = false
                        },
                        onSeekToTimestamp = { targetMs -> PlaybackManager.seekTo(targetMs) },
                        onDiscClick = { showDiscLyricsView = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscAndLyricsView(
    track: AudioTrack,
    isPlaying: Boolean,
    isOnlineTrack: Boolean,
    isOnlineSaved: Boolean,
    onToggleBookmark: () -> Unit,
    lyricsResult: LyricsResult,
    isLoadingLyrics: Boolean,
    currentPosMs: Long,
    lyricsOffsetMs: Long,
    onNudgeLyrics: (Long) -> Unit,
    maxDurationMs: Long,
    progressFraction: Float,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    onSeekToTimestamp: (Long) -> Unit,
    onDiscClick: () -> Unit
) {
    val listState = rememberLazyListState()

    val activeState = remember(lyricsResult, currentPosMs, lyricsOffsetMs) {
        if (!lyricsResult.isSynced || lyricsResult.syncedLines.isEmpty()) {
            com.lunaria.musicplayer.lyrics.ActiveLyricState(-1, false)
        } else {
            LyricsRepository.resolveActiveLyric(lyricsResult.syncedLines, currentPosMs + lyricsOffsetMs)
        }
    }
    val activeLineIndex = activeState.index

    // Keep the currently active synced line centered smoothly as playback progresses
    LaunchedEffect(activeLineIndex, activeState.instrumental, lyricsResult.isSynced) {
        if (lyricsResult.isSynced && activeLineIndex >= 0 && !activeState.instrumental) {
            // Wait briefly if LazyColumn hasn't finished initial measurement
            if (listState.layoutInfo.viewportSize.height == 0) {
                delay(50)
            }
            val viewportHeight = listState.layoutInfo.viewportSize.height
            val itemInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeLineIndex }
            val itemHalfHeight = (itemInfo?.size ?: 72) / 2
            val centerOffset = if (viewportHeight > 0) -((viewportHeight / 2) - itemHalfHeight) else -180
            listState.animateScrollToItem(
                index = activeLineIndex,
                scrollOffset = centerOffset
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // 1. Spinning Vinyl Disc (tapping returns to Standard View)
        SpinningVinylDisc(
            artworkModel = track.albumArtUri ?: track.uri,
            contentDescription = track.title,
            isPlaying = isPlaying,
            discSize = 192.dp,
            onClick = onDiscClick
        )

        Spacer(modifier = Modifier.height(12.dp))

        // 2. Track Info below the disc (with Bookmark button for online tracks)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = if (isOnlineTrack) Modifier.weight(1f, fill = false) else Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = track.title,
                    color = MetallicText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.artist,
                    color = MetallicMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onNudgeLyrics(-LyricsRepository.OFFSET_STEP_MS) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "Lyrics earlier 0.5s",
                        tint = MetallicMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = LyricsRepository.formatOffset(lyricsOffsetMs),
                    color = MetallicMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(
                    onClick = { onNudgeLyrics(LyricsRepository.OFFSET_STEP_MS) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Lyrics later 0.5s",
                        tint = MetallicMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (isOnlineTrack) {
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isOnlineSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = if (isOnlineSaved) "Remove from Saved" else "Save to Online Library",
                        tint = if (isOnlineSaved) SecondaryAccent else CopyrightColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 3. Spotify-Style Transparent Lyrics Region (directly over cosmic sparkles)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.14f to Color.Black,
                            0.86f to Color.Black,
                            1.0f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            when {
                isLoadingLyrics -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = SecondaryAccent,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Fetching lyrics...",
                            color = MetallicMuted,
                            fontSize = 13.sp
                        )
                    }
                }

                lyricsResult.isEmpty -> {
                    Text(
                        text = "No lyrics found for this track.",
                        color = MetallicMuted.copy(alpha = 0.7f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }

                lyricsResult.isSynced -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 64.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(lyricsResult.syncedLines) { index, line ->
                            val isActive = index == activeLineIndex && !activeState.instrumental
                            val isGap = index == activeLineIndex && activeState.instrumental
                            val lineAlpha by animateFloatAsState(
                                targetValue = if (isActive || isGap) 1.0f else 0.4f,
                                animationSpec = tween(220),
                                label = "LyricAlpha_$index"
                            )
                            Text(
                                text = if (line.instrumental || line.text.isBlank()) "♪" else line.text,
                                color = when {
                                    isActive -> SecondaryAccent
                                    isGap -> SecondaryAccent.copy(alpha = 0.8f)
                                    else -> MetallicText.copy(alpha = lineAlpha)
                                },
                                style = if (isActive) {
                                    TextStyle(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 28.sp,
                                        shadow = Shadow(
                                            color = SecondaryAccent.copy(alpha = 0.75f),
                                            offset = Offset.Zero,
                                            blurRadius = 16f
                                        )
                                    )
                                } else {
                                    TextStyle(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 23.sp
                                    )
                                },
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSeekToTimestamp((line.timeMs - lyricsOffsetMs).coerceAtLeast(0L)) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 48.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(lyricsResult.plainLines) { line ->
                            Text(
                                text = line,
                                color = MetallicText.copy(alpha = 0.8f),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 24.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // 4. Minimal Bottom Controls: Slim neon progress bar + compact Prev / Play-Pause / Next
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Slider(
                value = progressFraction,
                onValueChange = onScrubChange,
                onValueChangeFinished = onScrubFinished,
                colors = SliderDefaults.colors(
                    thumbColor = SecondaryAccent,
                    activeTrackColor = SecondaryAccent,
                    inactiveTrackColor = PrimaryGlow.copy(alpha = 0.25f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTime(currentPosMs),
                    color = SecondaryAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = formatTime(maxDurationMs),
                    color = MetallicMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { PlaybackManager.skipToPrevious() },
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous",
                        tint = MetallicText,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .shadow(
                            elevation = 14.dp,
                            shape = CircleShape,
                            spotColor = PrimaryGlow,
                            ambientColor = SecondaryAccent
                        )
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(PrimaryGlow, SecondaryAccent)
                            )
                        )
                        .clickable { PlaybackManager.togglePlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                IconButton(
                    onClick = { PlaybackManager.skipToNext() },
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next",
                        tint = MetallicText,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpinningVinylDisc(
    artworkModel: Any?,
    contentDescription: String,
    isPlaying: Boolean,
    discSize: Dp = 192.dp,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val rotation = remember { Animatable(0f) }

    // Continuous 18s rotation that freezes at exact angle when paused and resumes seamlessly
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (isActive) {
                val startAngle = rotation.value % 360f
                rotation.snapTo(startAngle)
                rotation.animateTo(
                    targetValue = startAngle + 360f,
                    animationSpec = tween(
                        durationMillis = 18000,
                        easing = LinearEasing
                    )
                )
            }
        } else {
            rotation.stop()
        }
    }

    Box(
        modifier = Modifier
            .size(discSize)
            .shadow(
                elevation = 24.dp,
                shape = CircleShape,
                spotColor = PrimaryGlow,
                ambientColor = SecondaryAccent
            )
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = rotation.value },
            contentAlignment = Alignment.Center
        ) {
            // Vinyl base + neon outer rim + dark concentric vinyl grooves
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)

                // Dark sleek vinyl disc background
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF14182B), Color(0xFF070912), Color(0xFF0C1020)),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )

                // Subtle rotating light sheen across vinyl grooves so spinning motion is clearly visible
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.12f to Color.White.copy(alpha = 0.08f),
                        0.25f to Color.Transparent,
                        0.50f to Color.Transparent,
                        0.62f to SecondaryAccent.copy(alpha = 0.08f),
                        0.75f to Color.Transparent,
                        1.0f to Color.Transparent
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = true
                )

                // Fine concentric vinyl groove rings in the outer 32% band
                val grooveRatios = listOf(0.94f, 0.89f, 0.84f, 0.79f, 0.74f)
                grooveRatios.forEachIndexed { idx, ratio ->
                    drawCircle(
                        color = if (idx % 2 == 0) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.55f),
                        radius = radius * ratio,
                        center = center,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }

                // Neon gradient outer rim (PrimaryGlow -> SecondaryAccent)
                drawCircle(
                    brush = Brush.linearGradient(
                        listOf(PrimaryGlow, SecondaryAccent, PrimaryGlow)
                    ),
                    radius = radius - 1.5.dp.toPx(),
                    center = center,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Prominently large center circular album art (~68% of total disc diameter)
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(artworkModel)
                    .crossfade(true)
                    .build(),
                placeholder = painterResource(id = R.drawable.ic_logo_lunaria),
                error = painterResource(id = R.drawable.ic_logo_lunaria),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize(0.68f)
                    .clip(CircleShape)
                    .border(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(listOf(PrimaryGlow.copy(alpha = 0.65f), SecondaryAccent.copy(alpha = 0.65f))),
                        shape = CircleShape
                    )
            )

            // Tiny dark spindle hole in the exact center
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(BackgroundDark)
                    .border(1.5.dp, MetallicMuted.copy(alpha = 0.6f), CircleShape)
            )
        }
    }
}

private fun formatTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%02d:%02d", minutes, seconds)
}
