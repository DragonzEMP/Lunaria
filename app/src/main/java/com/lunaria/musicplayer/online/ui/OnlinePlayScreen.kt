package com.lunaria.musicplayer.online.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.lunaria.musicplayer.online.AudioDownloadManager
import com.lunaria.musicplayer.online.model.OnlinePlaylist
import com.lunaria.musicplayer.online.model.OnlineTrack
import com.lunaria.musicplayer.player.AudioFxManager
import com.lunaria.musicplayer.player.PlaybackManager
import com.lunaria.musicplayer.ui.components.MiniPlayer
import com.lunaria.musicplayer.ui.equalizer.EqualizerScreen
import com.lunaria.musicplayer.ui.player.NowPlayingScreen
import com.lunaria.musicplayer.sync.PcRemoteBanner
import com.lunaria.musicplayer.sync.PcRemoteManager
import com.lunaria.musicplayer.sync.PcRemoteToggleButton
import com.lunaria.musicplayer.sync.SyncScreen
import com.lunaria.musicplayer.ui.settings.SettingsScreen
import com.lunaria.musicplayer.ui.theme.LocalThemeColors

@Composable
fun OnlinePlayScreen(
    onSwitchMode: () -> Unit,
    viewModel: OnlineViewModel = viewModel()
) {
    val themeColors = LocalThemeColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    val selectedTab by viewModel.selectedTab.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val searchErrorMessage by viewModel.searchErrorMessage.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val savedTracks by viewModel.savedTracks.collectAsState()
    val playlists by viewModel.playlists.collectAsState()

    val isExtracting by viewModel.isExtracting.collectAsState()
    val extractingTrackTitle by viewModel.extractingTrackTitle.collectAsState()
    val extractionErrorMessage by viewModel.extractionErrorMessage.collectAsState()

    val isHomeLoading by viewModel.isHomeLoading.collectAsState()
    val isHomeLoadingMore by viewModel.isHomeLoadingMore.collectAsState()
    val canLoadMoreHome by viewModel.canLoadMoreHome.collectAsState()
    val homeErrorMessage by viewModel.homeErrorMessage.collectAsState()
    val quickPicks by viewModel.quickPicks.collectAsState()
    val seedSectionQuery by viewModel.seedSectionQuery.collectAsState()
    val seedSectionTracks by viewModel.seedSectionTracks.collectAsState()
    val tasteSectionTracks by viewModel.tasteSectionTracks.collectAsState()
    val trendingTracks by viewModel.trendingTracks.collectAsState()
    val homeMood by viewModel.homeMood.collectAsState()
    val recentPlays by viewModel.recentPlays.collectAsState()

    val searchSuggestions by viewModel.searchSuggestions.collectAsState()
    val showSuggestions by viewModel.showSuggestions.collectAsState()

    val activeDownloadVideoId by AudioDownloadManager.activeDownloadVideoId.collectAsState()
    val downloadStatusText by AudioDownloadManager.downloadStatusText.collectAsState()
    val downloadFeedback by AudioDownloadManager.feedbackEvent.collectAsState()

    val currentTrack by PlaybackManager.currentTrack.collectAsState()
    val currentOnlineTrack by PlaybackManager.currentOnlineTrack.collectAsState()
    val currentPositionMs by PlaybackManager.currentPositionMs.collectAsState()
    var recordedRecentVideoId by remember { mutableStateOf<String?>(null) }

    androidx.compose.runtime.LaunchedEffect(currentOnlineTrack?.videoId) {
        recordedRecentVideoId = null
    }
    androidx.compose.runtime.LaunchedEffect(currentPositionMs, currentOnlineTrack?.videoId) {
        val track = currentOnlineTrack ?: return@LaunchedEffect
        if (currentPositionMs >= 15_000L && recordedRecentVideoId != track.videoId) {
            recordedRecentVideoId = track.videoId
            viewModel.recordRecentPlay(track)
        }
    }
    val pcRemoteActive by PcRemoteManager.isActive.collectAsState()
    val remotePlayback by PcRemoteManager.remoteState.collectAsState()
    val showMiniPlayer = currentTrack != null || (pcRemoteActive && remotePlayback?.track != null)

    androidx.compose.runtime.LaunchedEffect(downloadFeedback?.id) {
        downloadFeedback?.let { event ->
            Toast.makeText(
                context,
                event.message,
                if (event.isError) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
            ).show()
            AudioDownloadManager.consumeFeedback()
        }
    }

    androidx.compose.runtime.LaunchedEffect(extractionErrorMessage) {
        extractionErrorMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    var trackForPlaylistDialog by remember { mutableStateOf<OnlineTrack?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var isNowPlayingExpanded by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSyncScreen by remember { mutableStateOf(false) }

    // Disable EQ by default when entering Online Play mode unless user manually enabled it during this session
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!AudioFxManager.userManuallyEnabledEqInOnline) {
            AudioFxManager.setEnabled(false)
            AudioFxManager.setPreampGain(AudioFxManager.BASELINE_PREAMP_GAIN_MB)
            PlaybackManager.setMasterVolume(1.0f)
        }
    }

    BackHandler(enabled = isNowPlayingExpanded || showEqualizerSheet || showSettingsSheet || showSyncScreen) {
        when {
            showSyncScreen -> showSyncScreen = false
            showSettingsSheet -> showSettingsSheet = false
            showEqualizerSheet -> showEqualizerSheet = false
            else -> isNowPlayingExpanded = false
        }
    }

    if (showSyncScreen) {
        SyncScreen(onBack = { showSyncScreen = false }, modifier = Modifier.fillMaxSize())
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(themeColors.backgroundDark)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header: Title, Switch Mode Button & Settings Menu Button
            OnlineTopBar(
                onSwitchMode = onSwitchMode,
                onOpenMenu = { showSettingsSheet = true },
                themeColors = themeColors
            )

            PcRemoteBanner()

            // Neon Audio Extraction Loading Banner
            AnimatedVisibility(
                visible = isExtracting,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .border(
                            width = 1.dp,
                            brush = Brush.horizontalGradient(
                                listOf(themeColors.primaryGlow, themeColors.secondaryAccent)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ),
                    color = themeColors.surfaceDark.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = themeColors.secondaryAccent,
                            strokeWidth = 2.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Extracting audio stream…",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            extractingTrackTitle?.let { title ->
                                Text(
                                    text = title,
                                    fontSize = 11.sp,
                                    color = themeColors.metallicMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Stream Extraction Error Banner
            AnimatedVisibility(
                visible = extractionErrorMessage != null,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    color = Color(0xFF2A1515),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Error",
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = extractionErrorMessage ?: "Extraction failed",
                            fontSize = 12.sp,
                            color = Color(0xFFFFCDD2),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.clearExtractionError() },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss",
                                tint = themeColors.metallicMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // MP3 Download & Conversion Progress Banner
            AnimatedVisibility(
                visible = downloadStatusText != null,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .border(
                            width = 1.dp,
                            brush = Brush.horizontalGradient(
                                listOf(themeColors.secondaryAccent, themeColors.primaryGlow)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ),
                    color = themeColors.surfaceDark.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = themeColors.secondaryAccent,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = downloadStatusText.orEmpty(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { AudioDownloadManager.cancelDownload() },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel Download",
                                tint = themeColors.metallicMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Mode Tabs (Home, Search, Saved, Playlists)
            OnlineTabRow(
                selectedTab = selectedTab,
                onTabSelected = { viewModel.selectTab(it) },
                themeColors = themeColors
            )

            // Content Area based on Tab
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (selectedTab) {
                    OnlineTab.HOME -> {
                        HomeTabContent(
                            hasSeeds = searchHistory.isNotEmpty() || savedTracks.isNotEmpty() ||
                                playlists.isNotEmpty() || recentPlays.isNotEmpty() ||
                                quickPicks.isNotEmpty() || seedSectionTracks.isNotEmpty() ||
                                tasteSectionTracks.isNotEmpty() || trendingTracks.isNotEmpty(),
                            isLoading = isHomeLoading,
                            isLoadingMore = isHomeLoadingMore,
                            canLoadMore = canLoadMoreHome,
                            errorMessage = homeErrorMessage,
                            jumpBack = quickPicks,
                            seedQuery = seedSectionQuery,
                            seedTracks = seedSectionTracks,
                            tasteTracks = tasteSectionTracks,
                            trendingTracks = trendingTracks,
                            homeMood = homeMood,
                            onSelectMood = { viewModel.setHomeMood(it) },
                            savedTracks = savedTracks,
                            activeDownloadVideoId = activeDownloadVideoId,
                            onStartSearching = { viewModel.selectTab(OnlineTab.SEARCH) },
                            onRefreshFeed = { viewModel.refreshHomeFeed() },
                            onLoadMore = { viewModel.loadMoreHomeFeed() },
                            onPlayTrack = { viewModel.playTrack(it) },
                            onToggleSave = { viewModel.toggleSaveTrack(it) },
                            onAddToPlaylist = { trackForPlaylistDialog = it },
                            onDownloadTrack = { viewModel.downloadTrackAsMp3(it) },
                            themeColors = themeColors
                        )
                    }
                    OnlineTab.SEARCH -> {
                        SearchTabContent(
                            searchQuery = searchQuery,
                            onQueryChange = { viewModel.updateSearchQuery(it) },
                            onSearch = {
                                focusManager.clearFocus()
                                viewModel.performSearch()
                            },
                            suggestions = searchSuggestions,
                            showSuggestions = showSuggestions,
                            onSelectSuggestion = { suggestion ->
                                focusManager.clearFocus()
                                viewModel.selectSuggestion(suggestion)
                            },
                            isSearching = isSearching,
                            results = searchResults,
                            errorMessage = searchErrorMessage,
                            history = searchHistory,
                            onSelectHistory = {
                                focusManager.clearFocus()
                                viewModel.dismissSuggestions()
                                viewModel.performSearch(it)
                            },
                            onRemoveHistory = { viewModel.removeSearchHistory(it) },
                            onClearHistory = { viewModel.clearSearchHistory() },
                            savedTracks = savedTracks,
                            activeDownloadVideoId = activeDownloadVideoId,
                            onToggleSave = { viewModel.toggleSaveTrack(it) },
                            onPlayTrack = { viewModel.playTrack(it) },
                            onAddToPlaylist = { trackForPlaylistDialog = it },
                            onDownloadTrack = { viewModel.downloadTrackAsMp3(it) },
                            themeColors = themeColors
                        )
                    }
                    OnlineTab.SAVED -> {
                        SavedTabContent(
                            savedTracks = savedTracks,
                            activeDownloadVideoId = activeDownloadVideoId,
                            onPlayTrack = { viewModel.playTrack(it) },
                            onRemoveSave = { viewModel.toggleSaveTrack(it) },
                            onAddToPlaylist = { trackForPlaylistDialog = it },
                            onDownloadTrack = { viewModel.downloadTrackAsMp3(it) },
                            themeColors = themeColors
                        )
                    }
                    OnlineTab.PLAYLISTS -> {
                        PlaylistsTabContent(
                            playlists = playlists,
                            onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                            onDeletePlaylist = { viewModel.deletePlaylist(it) },
                            onPlayTrack = { viewModel.playTrack(it) },
                            onRemoveTrack = { pId, vId -> viewModel.removeTrackFromPlaylist(pId, vId) },
                            themeColors = themeColors
                        )
                    }
                }
            }

            // Persistent Mini-Player (local / stream or PC Remote session)
            if (showMiniPlayer) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    MiniPlayer(
                        onClick = { isNowPlayingExpanded = true }
                    )
                }
            }
        }

        // Add to Playlist Dialog
        trackForPlaylistDialog?.let { track ->
            AddToPlaylistDialog(
                track = track,
                playlists = playlists,
                onDismiss = { trackForPlaylistDialog = null },
                onSelectPlaylist = { playlistId ->
                    viewModel.addTrackToPlaylist(playlistId, track)
                    trackForPlaylistDialog = null
                    Toast.makeText(context, "Added to playlist!", Toast.LENGTH_SHORT).show()
                },
                onCreateNewPlaylist = { name ->
                    viewModel.createPlaylist(name)
                },
                themeColors = themeColors
            )
        }

        // Create Playlist Dialog
        if (showCreatePlaylistDialog) {
            CreatePlaylistDialog(
                onDismiss = { showCreatePlaylistDialog = false },
                onCreate = { name ->
                    viewModel.createPlaylist(name)
                    showCreatePlaylistDialog = false
                    Toast.makeText(context, "Playlist created!", Toast.LENGTH_SHORT).show()
                },
                themeColors = themeColors
            )
        }

        // Fullscreen "Now Playing" Screen Overlay
        AnimatedVisibility(
            visible = isNowPlayingExpanded,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(300)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(250)),
            modifier = Modifier.fillMaxSize()
        ) {
            NowPlayingScreen(
                onDismiss = { isNowPlayingExpanded = false },
                onNavigateToEqualizer = {
                    isNowPlayingExpanded = false
                    showEqualizerSheet = true
                }
            )
        }

        // Equalizer Overlay
        AnimatedVisibility(
            visible = showEqualizerSheet,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(300)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(250)),
            modifier = Modifier.fillMaxSize()
        ) {
            EqualizerScreen(
                onNavigateBack = {
                    showEqualizerSheet = false
                }
            )
        }

        // Settings / Menu Overlay
        AnimatedVisibility(
            visible = showSettingsSheet,
            enter = slideInHorizontally(
                initialOffsetX = { it },
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(250)),
            exit = slideOutHorizontally(
                targetOffsetX = { it },
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(220)),
            modifier = Modifier.fillMaxSize()
        ) {
            SettingsScreen(
                onRescanClick = {
                    Toast.makeText(
                        context,
                        "Switch to Local Play to rescan offline audio files",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onSwitchMode = {
                    showSettingsSheet = false
                    onSwitchMode()
                },
                onSyncDesktopClick = {
                    showSettingsSheet = false
                    showSyncScreen = true
                },
                onBackClick = {
                    showSettingsSheet = false
                }
            )
        }
    }
}

@Composable
private fun OnlineTopBar(
    onSwitchMode: () -> Unit,
    onOpenMenu: () -> Unit,
    themeColors: com.lunaria.musicplayer.ui.theme.ThemeColors
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "ONLINE PLAY",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                letterSpacing = 1.5.sp
            )
            Text(
                text = "Stream • Discover • Cloud Playlists",
                fontSize = 11.sp,
                color = themeColors.metallicMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PcRemoteToggleButton()
            // Switch Mode Button
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onSwitchMode() }
                    .border(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            listOf(
                                themeColors.primaryGlow.copy(alpha = 0.6f),
                                themeColors.secondaryAccent.copy(alpha = 0.6f)
                            )
                        ),
                        shape = RoundedCornerShape(20.dp)
                    ),
                color = themeColors.surfaceDark.copy(alpha = 0.7f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = "Switch Mode",
                        tint = themeColors.secondaryAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Switch Mode",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = themeColors.metallicText
                    )
                }
            }

            // Neon Menu / Settings Button
            IconButton(
                onClick = onOpenMenu,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(themeColors.surfaceDark.copy(alpha = 0.8f))
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                themeColors.primaryGlow.copy(alpha = 0.75f),
                                themeColors.secondaryAccent.copy(alpha = 0.75f)
                            )
                        ),
                        shape = CircleShape
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.Menu,
                    contentDescription = "Menu and Settings",
                    tint = themeColors.secondaryAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun OnlineTabRow(
    selectedTab: OnlineTab,
    onTabSelected: (OnlineTab) -> Unit,
    themeColors: com.lunaria.musicplayer.ui.theme.ThemeColors
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        OnlineTab.values().forEach { tab ->
            val isSelected = selectedTab == tab
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onTabSelected(tab) }
                    .border(
                        width = 1.dp,
                        color = if (isSelected) themeColors.primaryGlow else themeColors.surfaceVariantDark,
                        shape = RoundedCornerShape(12.dp)
                    ),
                color = if (isSelected) themeColors.primaryGlow.copy(alpha = 0.2f) else themeColors.surfaceDark
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.title,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) themeColors.secondaryAccent else themeColors.metallicMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeTabContent(
    hasSeeds: Boolean,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    canLoadMore: Boolean,
    errorMessage: String?,
    jumpBack: List<OnlineTrack>,
    seedQuery: String?,
    seedTracks: List<OnlineTrack>,
    tasteTracks: List<OnlineTrack>,
    trendingTracks: List<OnlineTrack>,
    homeMood: HomeMood,
    onSelectMood: (HomeMood) -> Unit,
    savedTracks: List<OnlineTrack>,
    activeDownloadVideoId: String?,
    onStartSearching: () -> Unit,
    onRefreshFeed: () -> Unit,
    onLoadMore: () -> Unit,
    onPlayTrack: (OnlineTrack) -> Unit,
    onToggleSave: (OnlineTrack) -> Unit,
    onAddToPlaylist: (OnlineTrack) -> Unit,
    onDownloadTrack: (OnlineTrack) -> Unit,
    themeColors: com.lunaria.musicplayer.ui.theme.ThemeColors
) {
    if (!hasSeeds && !isLoading && jumpBack.isEmpty() && seedTracks.isEmpty() && tasteTracks.isEmpty() && trendingTracks.isEmpty()) {
        // Empty State (No Search History & No Saved Tracks)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        width = 1.2.dp,
                        brush = Brush.linearGradient(
                            listOf(themeColors.primaryGlow, themeColors.secondaryAccent)
                        ),
                        shape = RoundedCornerShape(22.dp)
                    ),
                color = themeColors.surfaceDark.copy(alpha = 0.9f),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(themeColors.primaryGlow.copy(alpha = 0.16f))
                            .border(1.dp, themeColors.secondaryAccent.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = themeColors.secondaryAccent,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Text(
                        text = "Your Personal Mix Awaits",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "Search for a few songs to unlock personalized recommendations.",
                        fontSize = 13.sp,
                        color = themeColors.metallicMuted,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = onStartSearching,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        contentPadding = PaddingValues(0.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(themeColors.primaryGlow, themeColors.secondaryAccent)
                                    ),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Start Searching",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Home Header with Shuffle / Refresh Feed button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "For You",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Plays, saves, playlists, and searches",
                    fontSize = 11.sp,
                    color = themeColors.metallicMuted
                )
            }

            IconButton(
                onClick = onRefreshFeed,
                enabled = !isLoading,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(themeColors.surfaceDark)
                    .border(
                        width = 1.dp,
                        color = themeColors.secondaryAccent.copy(alpha = if (isLoading) 0.25f else 0.65f),
                        shape = CircleShape
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = "Shuffle / Refresh Feed",
                    tint = if (isLoading) themeColors.metallicMuted else themeColors.secondaryAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        when {
            isLoading && jumpBack.isEmpty() && seedTracks.isEmpty() && tasteTracks.isEmpty() && trendingTracks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = themeColors.secondaryAccent)
                        Text(
                            text = "Curating your personal mix...",
                            fontSize = 13.sp,
                            color = themeColors.metallicMuted
                        )
                    }
                }
            }

            errorMessage != null && jumpBack.isEmpty() && seedTracks.isEmpty() && tasteTracks.isEmpty() && trendingTracks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFFFF5252).copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                        color = themeColors.surfaceDark,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = errorMessage,
                                fontSize = 13.sp,
                                color = Color(0xFFFFCDD2),
                                textAlign = TextAlign.Center
                            )
                            TextButton(onClick = onRefreshFeed) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = themeColors.secondaryAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Refresh Mix", color = themeColors.secondaryAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (jumpBack.isNotEmpty()) {
                        item(key = "header_jump_back") {
                            HomeSectionHeader(
                                title = "Jump Back In",
                                accentColor = themeColors.secondaryAccent
                            )
                        }
                        item(key = "row_jump_back") {
                            HomeTrackRow(tracks = jumpBack, onPlayTrack = onPlayTrack, themeColors = themeColors)
                        }
                    }

                    item(key = "mood_chips") {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HomeMood.entries.forEach { mood ->
                                val selected = mood == homeMood
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { onSelectMood(mood) }
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) themeColors.secondaryAccent else themeColors.surfaceVariantDark,
                                            shape = RoundedCornerShape(20.dp)
                                        ),
                                    color = if (selected) themeColors.secondaryAccent.copy(alpha = 0.18f) else themeColors.surfaceDark,
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Text(
                                        text = mood.label,
                                        color = if (selected) themeColors.secondaryAccent else themeColors.metallicText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (seedTracks.isNotEmpty()) {
                        item(key = "header_because") {
                            HomeSectionHeader(
                                title = if (!seedQuery.isNullOrBlank()) {
                                    "Because you listened to \"$seedQuery\""
                                } else {
                                    "Because you listened"
                                },
                                accentColor = themeColors.primaryGlow,
                                topPadding = 12.dp
                            )
                        }
                        item(key = "row_because") {
                            HomeTrackRow(tracks = seedTracks, onPlayTrack = onPlayTrack, themeColors = themeColors)
                        }
                    }

                    if (tasteTracks.isNotEmpty()) {
                        item(key = "header_made_for_you") {
                            HomeSectionHeader(
                                title = "Made For You",
                                accentColor = themeColors.secondaryAccent,
                                topPadding = 12.dp
                            )
                        }
                        item(key = "row_made_for_you") {
                            HomeTrackRow(tracks = tasteTracks, onPlayTrack = onPlayTrack, themeColors = themeColors)
                        }
                    }

                    if (trendingTracks.isNotEmpty()) {
                        item(key = "header_trending") {
                            HomeSectionHeader(
                                title = if (homeMood == HomeMood.ALL) "Trending / Explore" else "Explore · ${homeMood.label}",
                                accentColor = themeColors.primaryGlow,
                                topPadding = 12.dp
                            )
                        }
                        item(key = "row_trending") {
                            HomeTrackRow(tracks = trendingTracks, onPlayTrack = onPlayTrack, themeColors = themeColors)
                        }
                    }

                    if (canLoadMore) {
                        item(key = "home_show_more_btn") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, bottom = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(enabled = !isLoadingMore) { onLoadMore() }
                                        .border(
                                            width = 1.2.dp,
                                            brush = Brush.horizontalGradient(
                                                listOf(themeColors.primaryGlow, themeColors.secondaryAccent)
                                            ),
                                            shape = RoundedCornerShape(16.dp)
                                        ),
                                    color = themeColors.primaryGlow.copy(alpha = 0.16f)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 13.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isLoadingMore) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = themeColors.secondaryAccent,
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = "Loading More...",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = themeColors.secondaryAccent
                                            )
                                        } else {
                                            Text(
                                                text = "Show More",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                letterSpacing = 0.6.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSectionHeader(
    title: String,
    accentColor: Color,
    topPadding: androidx.compose.ui.unit.Dp = 4.dp
) {
    Row(
        modifier = Modifier.padding(top = topPadding, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor)
        )
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeTrackRow(
    tracks: List<OnlineTrack>,
    onPlayTrack: (OnlineTrack) -> Unit,
    themeColors: com.lunaria.musicplayer.ui.theme.ThemeColors,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        items(tracks, key = { it.videoId }) { track ->
            Surface(
                modifier = Modifier
                    .width(148.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onPlayTrack(track) }
                    .border(1.dp, themeColors.surfaceVariantDark, RoundedCornerShape(14.dp)),
                color = themeColors.surfaceDark,
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(128.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.channel,
                        color = themeColors.metallicMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchTabContent(
    searchQuery: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    suggestions: List<String>,
    showSuggestions: Boolean,
    onSelectSuggestion: (String) -> Unit,
    isSearching: Boolean,
    results: List<OnlineTrack>,
    errorMessage: String?,
    history: List<String>,
    onSelectHistory: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    savedTracks: List<OnlineTrack>,
    activeDownloadVideoId: String?,
    onToggleSave: (OnlineTrack) -> Unit,
    onPlayTrack: (OnlineTrack) -> Unit,
    onAddToPlaylist: (OnlineTrack) -> Unit,
    onDownloadTrack: (OnlineTrack) -> Unit,
    themeColors: com.lunaria.musicplayer.ui.theme.ThemeColors
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Neon Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text("Search songs, artists, albums...", fontSize = 13.sp, color = themeColors.metallicMuted)
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = themeColors.secondaryAccent
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear",
                                tint = themeColors.metallicMuted
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = themeColors.primaryGlow,
                    unfocusedBorderColor = themeColors.surfaceVariantDark,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = themeColors.metallicText,
                    cursorColor = themeColors.secondaryAccent,
                    focusedContainerColor = themeColors.surfaceDark,
                    unfocusedContainerColor = themeColors.surfaceDark
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() })
            )

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSearch() }
                    .border(
                        width = 1.dp,
                        color = themeColors.primaryGlow,
                        shape = RoundedCornerShape(14.dp)
                    ),
                color = themeColors.primaryGlow.copy(alpha = 0.25f)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Submit Search",
                        tint = themeColors.secondaryAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Live YouTube-Style Autocomplete Suggestions Dropdown
        AnimatedVisibility(
            visible = showSuggestions && suggestions.isNotEmpty(),
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .border(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            listOf(themeColors.primaryGlow.copy(alpha = 0.65f), themeColors.secondaryAccent.copy(alpha = 0.65f))
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ),
                color = themeColors.surfaceDark.copy(alpha = 0.98f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    suggestions.forEachIndexed { idx, suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectSuggestion(suggestion) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = themeColors.secondaryAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = suggestion,
                                fontSize = 13.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Default.NorthWest,
                                contentDescription = "Use suggestion",
                                tint = themeColors.metallicMuted,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        if (idx < suggestions.lastIndex) {
                            HorizontalDivider(
                                color = themeColors.surfaceVariantDark.copy(alpha = 0.65f),
                                thickness = 0.6.dp
                            )
                        }
                    }
                }
            }
        }

        // Loading Indicator
        if (isSearching) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = themeColors.secondaryAccent)
            }
        }

        // Error message banner
        errorMessage?.let { msg ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = Color(0xFF2A1515),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Error",
                        tint = Color(0xFFFF5252),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = msg,
                        fontSize = 12.sp,
                        color = Color(0xFFFFCDD2)
                    )
                }
            }
        }

        // Search History Section (Displayed when results are empty and not actively searching)
        if (results.isEmpty() && !isSearching && history.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "History",
                            tint = themeColors.secondaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Recent Searches (${history.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = themeColors.metallicText
                        )
                    }

                    TextButton(onClick = onClearHistory) {
                        Text(
                            text = "Clear All",
                            fontSize = 11.sp,
                            color = Color(0xFFFF5252)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    history.forEach { queryItem ->
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectHistory(queryItem) }
                                .border(
                                    width = 1.dp,
                                    color = themeColors.surfaceVariantDark,
                                    shape = RoundedCornerShape(14.dp)
                                ),
                            color = themeColors.surfaceDark
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = queryItem,
                                    fontSize = 12.sp,
                                    color = themeColors.metallicText,
                                    maxLines = 1
                                )
                                IconButton(
                                    onClick = { onRemoveHistory(queryItem) },
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove",
                                        tint = themeColors.metallicMuted,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Search Results List
        if (results.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(results, key = { it.videoId }) { track ->
                    val isSaved = savedTracks.any { it.videoId == track.videoId }
                    OnlineTrackRowItem(
                        track = track,
                        isSaved = isSaved,
                        isDownloading = activeDownloadVideoId == track.videoId,
                        onPlay = { onPlayTrack(track) },
                        onToggleSave = { onToggleSave(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onDownload = { onDownloadTrack(track) },
                        themeColors = themeColors
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedTabContent(
    savedTracks: List<OnlineTrack>,
    activeDownloadVideoId: String?,
    onPlayTrack: (OnlineTrack) -> Unit,
    onRemoveSave: (OnlineTrack) -> Unit,
    onAddToPlaylist: (OnlineTrack) -> Unit,
    onDownloadTrack: (OnlineTrack) -> Unit,
    themeColors: com.lunaria.musicplayer.ui.theme.ThemeColors
) {
    if (savedTracks.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.BookmarkBorder,
                    contentDescription = null,
                    tint = themeColors.secondaryAccent.copy(alpha = 0.4f),
                    modifier = Modifier.size(56.dp)
                )
                Text(
                    text = "No saved songs yet",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Tap the bookmark icon on any track to save it here for instant direct playback.",
                    fontSize = 12.sp,
                    color = themeColors.metallicMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(savedTracks, key = { it.videoId }) { track ->
                OnlineTrackRowItem(
                    track = track,
                    isSaved = true,
                    isDownloading = activeDownloadVideoId == track.videoId,
                    onPlay = { onPlayTrack(track) },
                    onToggleSave = { onRemoveSave(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onDownload = { onDownloadTrack(track) },
                    themeColors = themeColors
                )
            }
        }
    }
}

@Composable
private fun PlaylistsTabContent(
    playlists: List<OnlinePlaylist>,
    onCreatePlaylistClick: () -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onPlayTrack: (OnlineTrack) -> Unit,
    onRemoveTrack: (playlistId: String, videoId: String) -> Unit,
    themeColors: com.lunaria.musicplayer.ui.theme.ThemeColors
) {
    var expandedPlaylistId by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Create Playlist Row Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "My Cloud Playlists",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onCreatePlaylistClick() }
                    .border(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            listOf(themeColors.primaryGlow, themeColors.secondaryAccent)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ),
                color = themeColors.primaryGlow.copy(alpha = 0.2f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "New Playlist",
                        tint = themeColors.secondaryAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "New Playlist",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = themeColors.metallicText
                    )
                }
            }
        }

        if (playlists.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                        contentDescription = null,
                        tint = themeColors.primaryGlow.copy(alpha = 0.4f),
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = "No custom playlists yet",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Create a custom playlist to group your favorite online music streams.",
                        fontSize = 12.sp,
                        color = themeColors.metallicMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    val isExpanded = expandedPlaylistId == playlist.id
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = 1.dp,
                                color = if (isExpanded) themeColors.primaryGlow else themeColors.surfaceVariantDark,
                                shape = RoundedCornerShape(14.dp)
                            ),
                        color = themeColors.surfaceDark
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedPlaylistId = if (isExpanded) null else playlist.id
                                    }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.size(42.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        color = themeColors.surfaceVariantDark
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.MusicNote,
                                                contentDescription = null,
                                                tint = themeColors.secondaryAccent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    Column {
                                        Text(
                                            text = playlist.name,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "${playlist.tracks.size} tracks",
                                            fontSize = 12.sp,
                                            color = themeColors.metallicMuted
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onDeletePlaylist(playlist.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete Playlist",
                                            tint = Color(0xFFFF5252).copy(alpha = 0.7f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Icon(
                                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = themeColors.metallicMuted
                                    )
                                }
                            }

                            // Expanded Playlist Tracks
                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (playlist.tracks.isEmpty()) {
                                        Text(
                                            text = "No tracks in this playlist yet. Add songs using the + button in Search or Saved.",
                                            fontSize = 11.sp,
                                            color = themeColors.metallicMuted,
                                            modifier = Modifier.padding(vertical = 8.dp)
                                        )
                                    } else {
                                        playlist.tracks.forEach { track ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(themeColors.surfaceVariantDark.copy(alpha = 0.4f))
                                                    .clickable { onPlayTrack(track) }
                                                    .padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    AsyncImage(
                                                        model = track.thumbnailUrl,
                                                        contentDescription = null,
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .clip(RoundedCornerShape(6.dp)),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = track.title,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = Color.White,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = track.channel,
                                                            fontSize = 10.sp,
                                                            color = themeColors.metallicMuted,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }

                                                IconButton(
                                                    onClick = { onRemoveTrack(playlist.id, track.videoId) },
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = "Remove from playlist",
                                                        tint = themeColors.metallicMuted,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineTrackRowItem(
    track: OnlineTrack,
    isSaved: Boolean,
    isDownloading: Boolean = false,
    onPlay: () -> Unit,
    onToggleSave: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownload: () -> Unit,
    themeColors: com.lunaria.musicplayer.ui.theme.ThemeColors
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onPlay() }
            .border(
                width = 1.dp,
                color = themeColors.surfaceVariantDark,
                shape = RoundedCornerShape(12.dp)
            ),
        color = themeColors.surfaceDark
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Video Thumbnail
            Box(
                modifier = Modifier
                    .size(width = 76.dp, height = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black)
            ) {
                AsyncImage(
                    model = track.thumbnailUrl,
                    contentDescription = track.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Title & Channel
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.channel,
                    fontSize = 11.sp,
                    color = themeColors.secondaryAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Actions: Download MP3, Bookmark Save toggle & Add to playlist (+)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onDownload,
                    enabled = !isDownloading,
                    modifier = Modifier.size(32.dp)
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = themeColors.secondaryAccent,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Download MP3",
                            tint = themeColors.secondaryAccent.copy(alpha = 0.85f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onToggleSave,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = if (isSaved) "Unsave" else "Save",
                        tint = if (isSaved) themeColors.secondaryAccent else themeColors.metallicMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = onAddToPlaylist,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = themeColors.metallicMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddToPlaylistDialog(
    track: OnlineTrack,
    playlists: List<OnlinePlaylist>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (String) -> Unit,
    onCreateNewPlaylist: (String) -> Unit,
    themeColors: com.lunaria.musicplayer.ui.theme.ThemeColors
) {
    var showCreateSubdialog by remember { mutableStateOf(false) }

    if (showCreateSubdialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateSubdialog = false },
            onCreate = { name ->
                onCreateNewPlaylist(name)
                showCreateSubdialog = false
            },
            themeColors = themeColors
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = themeColors.surfaceDark,
        title = {
            Text(
                text = "Add to Playlist",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = track.title,
                    fontSize = 12.sp,
                    color = themeColors.secondaryAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (playlists.isEmpty()) {
                    Text(
                        text = "No playlists found. Create your first playlist below:",
                        fontSize = 12.sp,
                        color = themeColors.metallicMuted
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(playlists, key = { it.id }) { pl ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectPlaylist(pl.id) }
                                    .border(
                                        width = 1.dp,
                                        color = themeColors.surfaceVariantDark,
                                        shape = RoundedCornerShape(8.dp)
                                    ),
                                color = themeColors.surfaceVariantDark.copy(alpha = 0.5f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = pl.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "${pl.tracks.size} tracks",
                                        fontSize = 11.sp,
                                        color = themeColors.metallicMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { showCreateSubdialog = true }) {
                Text("+ New Playlist", color = themeColors.primaryGlow)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = themeColors.metallicMuted)
            }
        }
    )
}

@Composable
private fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
    themeColors: com.lunaria.musicplayer.ui.theme.ThemeColors
) {
    var playlistName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = themeColors.surfaceDark,
        title = {
            Text(
                text = "New Playlist",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    placeholder = { Text("Playlist name", fontSize = 13.sp, color = themeColors.metallicMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = themeColors.primaryGlow,
                        unfocusedBorderColor = themeColors.surfaceVariantDark,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = themeColors.metallicText
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (playlistName.isNotBlank()) {
                        onCreate(playlistName.trim())
                    }
                }
            ) {
                Text("Create", color = themeColors.secondaryAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = themeColors.metallicMuted)
            }
        }
    )
}
