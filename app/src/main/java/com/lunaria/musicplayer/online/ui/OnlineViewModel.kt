package com.lunaria.musicplayer.online.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lunaria.musicplayer.online.AudioDownloadManager
import com.lunaria.musicplayer.online.OnlineRepository
import com.lunaria.musicplayer.online.YouTubeSearchService
import com.lunaria.musicplayer.online.YouTubeStreamExtractor
import com.lunaria.musicplayer.online.model.OnlinePlaylist
import com.lunaria.musicplayer.online.model.OnlineTrack
import com.lunaria.musicplayer.online.model.RecentPlay
import com.lunaria.musicplayer.player.PlaybackManager
import com.lunaria.musicplayer.sync.PcRemoteManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class OnlineTab(val title: String) {
    HOME("Home"),
    SEARCH("Search"),
    SAVED("Saved"),
    PLAYLISTS("Playlists")
}

enum class HomeMood(val label: String, val suffix: String, val trendingQuery: String) {
    ALL("All", "", "trending music this week"),
    SYNTHWAVE("Synthwave", " synthwave mix", "synthwave retrowave mix"),
    LOFI("Lo-Fi", " lo-fi chill", "lo-fi hip hop beats"),
    BANGLA("Bangla", " bangla song", "bangla hits mix"),
    HINDI("Hindi", " hindi song", "bollywood hits mix"),
    OST("OST", " game ost", "best game ost mix"),
    GAMING("Gaming", " gaming music", "gaming music mix"),
}

class OnlineViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = OnlineRepository(application.applicationContext)
    private val searchService = YouTubeSearchService()

    // Tab state (Home is default)
    private val _selectedTab = MutableStateFlow(OnlineTab.HOME)
    val selectedTab: StateFlow<OnlineTab> = _selectedTab.asStateFlow()

    fun selectTab(tab: OnlineTab) {
        _selectedTab.value = tab
    }

    // Personalized Home Feed state (cached & expandable)
    private val _isHomeLoading = MutableStateFlow(false)
    val isHomeLoading: StateFlow<Boolean> = _isHomeLoading.asStateFlow()

    private val _isHomeLoadingMore = MutableStateFlow(false)
    val isHomeLoadingMore: StateFlow<Boolean> = _isHomeLoadingMore.asStateFlow()

    private val _canLoadMoreHome = MutableStateFlow(false)
    val canLoadMoreHome: StateFlow<Boolean> = _canLoadMoreHome.asStateFlow()

    private val _homeErrorMessage = MutableStateFlow<String?>(null)
    val homeErrorMessage: StateFlow<String?> = _homeErrorMessage.asStateFlow()

    private val _quickPicks = MutableStateFlow<List<OnlineTrack>>(emptyList())
    val quickPicks: StateFlow<List<OnlineTrack>> = _quickPicks.asStateFlow()

    private val _seedSectionQuery = MutableStateFlow<String?>(null)
    val seedSectionQuery: StateFlow<String?> = _seedSectionQuery.asStateFlow()

    private val _seedSectionTracks = MutableStateFlow<List<OnlineTrack>>(emptyList())
    val seedSectionTracks: StateFlow<List<OnlineTrack>> = _seedSectionTracks.asStateFlow()

    private val _tasteSectionTracks = MutableStateFlow<List<OnlineTrack>>(emptyList())
    val tasteSectionTracks: StateFlow<List<OnlineTrack>> = _tasteSectionTracks.asStateFlow()

    private val _trendingTracks = MutableStateFlow<List<OnlineTrack>>(emptyList())
    val trendingTracks: StateFlow<List<OnlineTrack>> = _trendingTracks.asStateFlow()

    private val _homeMood = MutableStateFlow(HomeMood.ALL)
    val homeMood: StateFlow<HomeMood> = _homeMood.asStateFlow()

    private var hasLoadedHomeFeed = false
    private val homeSeenVideoIds = mutableSetOf<String>()
    private val homeOverflowPool = mutableListOf<OnlineTrack>()
    private val usedHomeQueryKeys = mutableSetOf<String>()
    private var lastVariationIndex = 0

    // Search & Live Autocomplete state
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()

    private val _showSuggestions = MutableStateFlow(false)
    val showSuggestions: StateFlow<Boolean> = _showSuggestions.asStateFlow()

    private var suggestionJob: Job? = null

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchResults = MutableStateFlow<List<OnlineTrack>>(emptyList())
    val searchResults: StateFlow<List<OnlineTrack>> = _searchResults.asStateFlow()

    private val _searchErrorMessage = MutableStateFlow<String?>(null)
    val searchErrorMessage: StateFlow<String?> = _searchErrorMessage.asStateFlow()

    // Stream Extraction state
    private val _isExtracting = MutableStateFlow(false)
    val isExtracting: StateFlow<Boolean> = _isExtracting.asStateFlow()

    private val _extractingTrackTitle = MutableStateFlow<String?>(null)
    val extractingTrackTitle: StateFlow<String?> = _extractingTrackTitle.asStateFlow()

    private val _extractionErrorMessage = MutableStateFlow<String?>(null)
    val extractionErrorMessage: StateFlow<String?> = _extractionErrorMessage.asStateFlow()

    // History, Saved & Playlists from repository
    val searchHistory: StateFlow<List<String>> = repository.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedTracks: StateFlow<List<OnlineTrack>> = repository.savedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<OnlinePlaylist>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentPlays: StateFlow<List<RecentPlay>> = repository.recentPlays
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            combine(
                repository.searchHistory,
                repository.savedTracks,
                repository.playlists,
                repository.recentPlays,
            ) { hist, saved, lists, recents ->
                Quad(hist, saved, lists, recents)
            }.collect { snap ->
                if (!hasLoadedHomeFeed) {
                    loadHomeFeed(
                        historySnapshot = snap.a,
                        savedSnapshot = snap.b,
                        playlistsSnapshot = snap.c,
                        recentSnapshot = snap.d,
                        forceRefresh = false,
                    )
                }
            }
        }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private data class SeedSource(
        val label: String,
        val artistHint: String? = null,
        val isFromHistory: Boolean,
        val kind: String = "search",
    )

    private fun artistHintFrom(raw: String): String? {
        val cleaned = raw.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "").trim()
        return cleaned.takeIf { it.isNotEmpty() && !it.equals("YouTube", true) }
    }

    private fun recentToTrack(play: RecentPlay): OnlineTrack {
        return OnlineTrack(play.videoId, play.title, play.channel, play.thumbnailUrl)
    }

    /** Same seed strategy as Desktop `homeFeed.ts` `buildSeedPool`. */
    private fun buildSeedPool(
        historySnapshot: List<String>,
        savedSnapshot: List<OnlineTrack>,
        playlistsSnapshot: List<OnlinePlaylist>,
        recentSnapshot: List<RecentPlay>,
    ): List<SeedSource> {
        val seeds = mutableListOf<SeedSource>()
        val seenLabels = mutableSetOf<String>()

        fun push(seed: SeedSource) {
            val key = seed.label.lowercase()
            if (seed.label.isNotEmpty() && seenLabels.add(key)) seeds.add(seed)
        }

        historySnapshot.take(15).forEach { raw ->
            val clean = raw.trim()
            if (clean.isNotEmpty()) push(SeedSource(label = clean, isFromHistory = true, kind = "search"))
        }

        savedSnapshot.take(10).forEach { track ->
            push(
                SeedSource(
                    label = cleanTrackSeed(track.title),
                    artistHint = artistHintFrom(track.channel),
                    isFromHistory = false,
                    kind = "saved",
                ),
            )
        }

        val playlistTracks = playlistsSnapshot.flatMap { it.tracks }
        playlistTracks.take(12).forEach { track ->
            push(
                SeedSource(
                    label = cleanTrackSeed(track.title),
                    artistHint = artistHintFrom(track.channel),
                    isFromHistory = false,
                    kind = "playlist",
                ),
            )
        }

        recentSnapshot.take(12).forEach { play ->
            push(
                SeedSource(
                    label = cleanTrackSeed(play.title),
                    artistHint = artistHintFrom(play.channel),
                    isFromHistory = false,
                    kind = "recent",
                ),
            )
        }

        val artistCounts = mutableMapOf<String, Int>()
        fun bump(name: String?) {
            val n = name?.lowercase() ?: return
            artistCounts[n] = (artistCounts[n] ?: 0) + 1
        }
        savedSnapshot.forEach { bump(artistHintFrom(it.channel)) }
        playlistTracks.forEach { bump(artistHintFrom(it.channel)) }
        recentSnapshot.forEach { bump(artistHintFrom(it.channel)) }
        artistCounts.entries.sortedByDescending { it.value }.take(6).forEach { (artist, _) ->
            push(SeedSource(label = artist, artistHint = artist, isFromHistory = false, kind = "artist"))
        }

        return seeds
    }

    fun setHomeMood(mood: HomeMood) {
        if (_homeMood.value == mood) return
        _homeMood.value = mood
        loadHomeFeed(
            historySnapshot = searchHistory.value,
            savedSnapshot = savedTracks.value,
            playlistsSnapshot = playlists.value,
            recentSnapshot = recentPlays.value,
            forceRefresh = true,
        )
    }

    fun recordRecentPlay(track: OnlineTrack) {
        viewModelScope.launch { repository.recordRecentPlay(track) }
    }

    private fun buildVariedQueries(seeds: List<SeedSource>, desiredCount: Int): List<Pair<SeedSource, String>> {
        val variations = listOf<(SeedSource) -> String>(
            { "${it.artistHint ?: it.label} official audio" },
            { "${it.artistHint ?: it.label} mix" },
            { "${it.artistHint ?: it.label} best songs" },
            { "${it.label} vibe" },
            { "${it.label} similar songs" },
            { "${it.label} acoustic" },
        )

        val chosen = mutableListOf<Pair<SeedSource, String>>()
        val shuffledSeeds = seeds.shuffled()

        for (round in 0 until variations.size) {
            val varIdx = (lastVariationIndex + round) % variations.size
            val builder = variations[varIdx]
            for (seed in shuffledSeeds) {
                val query = builder(seed).trim()
                val key = query.lowercase()
                if (usedHomeQueryKeys.add(key)) {
                    chosen.add(seed to query)
                    if (chosen.size >= desiredCount) {
                        lastVariationIndex = (varIdx + 1) % variations.size
                        return chosen
                    }
                }
            }
        }

        lastVariationIndex = (lastVariationIndex + 1) % variations.size
        return chosen
    }

    fun refreshHomeFeed() {
        loadHomeFeed(
            historySnapshot = searchHistory.value,
            savedSnapshot = savedTracks.value,
            playlistsSnapshot = playlists.value,
            recentSnapshot = recentPlays.value,
            forceRefresh = true,
        )
    }

    private fun loadHomeFeed(
        historySnapshot: List<String>,
        savedSnapshot: List<OnlineTrack>,
        playlistsSnapshot: List<OnlinePlaylist> = playlists.value,
        recentSnapshot: List<RecentPlay> = recentPlays.value,
        forceRefresh: Boolean,
    ) {
        if (hasLoadedHomeFeed && !forceRefresh) return
        if (_isHomeLoading.value) return

        val seedPool = buildSeedPool(historySnapshot, savedSnapshot, playlistsSnapshot, recentSnapshot)
        val jumpSeen = mutableSetOf<String>()
        val jumpBack = mutableListOf<OnlineTrack>()
        for (item in recentSnapshot.map { recentToTrack(it) } + savedSnapshot + playlistsSnapshot.flatMap { it.tracks }) {
            if (jumpSeen.add(item.videoId)) jumpBack.add(item)
            if (jumpBack.size >= 12) break
        }

        hasLoadedHomeFeed = true
        homeSeenVideoIds.clear()
        homeOverflowPool.clear()
        usedHomeQueryKeys.clear()

        viewModelScope.launch {
            _isHomeLoading.value = true
            _homeErrorMessage.value = null
            _quickPicks.value = jumpBack

            val mood = _homeMood.value
            val suffix = mood.suffix
            val featuredSeed = seedPool.firstOrNull { it.kind == "recent" || it.kind == "saved" || it.kind == "artist" }
                ?: seedPool.firstOrNull { it.isFromHistory }
                ?: seedPool.firstOrNull()
            val queryBatch = buildVariedQueries(seedPool.ifEmpty {
                listOf(SeedSource("music", isFromHistory = false, kind = "search"))
            }, desiredCount = 5)

            val jobs = mutableListOf<Pair<String, String>>()
            queryBatch.take(2).forEach { (_, q) -> jobs.add("because" to "$q$suffix") }
            queryBatch.drop(2).take(2).forEach { (_, q) -> jobs.add("taste" to "$q$suffix") }
            jobs.add("trending" to mood.trendingQuery)
            queryBatch.getOrNull(4)?.let { (_, q) -> jobs.add("taste" to "$q$suffix") }
            if (jobs.size < 5) jobs.add("trending" to "chill synthwave music")

            try {
                val results = jobs.map { (bucket, query) ->
                    async { Triple(bucket, query, searchService.searchMusic(query)) }
                }.awaitAll()

                val becauseBuckets = mutableListOf<List<OnlineTrack>>()
                val tasteBuckets = mutableListOf<List<OnlineTrack>>()
                val trendingBuckets = mutableListOf<List<OnlineTrack>>()
                var firstFailure: String? = null

                for ((bucket, _, res) in results) {
                    res.onSuccess { list ->
                        val deduped = list.filter { homeSeenVideoIds.add(it.videoId) }
                        if (deduped.isEmpty()) return@onSuccess
                        when (bucket) {
                            "because" -> becauseBuckets.add(deduped)
                            "trending" -> trendingBuckets.add(deduped)
                            else -> tasteBuckets.add(deduped)
                        }
                    }.onFailure { err ->
                        if (firstFailure == null) firstFailure = err.message
                    }
                }

                var because = interleaveLists(becauseBuckets).take(12)
                var taste = interleaveLists(tasteBuckets).take(16)
                var trending = interleaveLists(trendingBuckets).take(16)
                if (because.isEmpty() && taste.isNotEmpty()) {
                    because = taste.take(8)
                    taste = taste.drop(8)
                }
                val used = (because + taste + trending).map { it.videoId }.toSet()
                homeOverflowPool.addAll(
                    interleaveLists(becauseBuckets + tasteBuckets + trendingBuckets).filter { it.videoId !in used },
                )

                val hasRows = jumpBack.isNotEmpty() || because.isNotEmpty() || taste.isNotEmpty() || trending.isNotEmpty()
                if (!hasRows && firstFailure != null) {
                    hasLoadedHomeFeed = false
                    _homeErrorMessage.value = firstFailure
                    _canLoadMoreHome.value = false
                } else {
                    _seedSectionQuery.value = featuredSeed?.artistHint ?: featuredSeed?.label
                    _seedSectionTracks.value = because
                    _tasteSectionTracks.value = taste
                    _trendingTracks.value = trending
                    _canLoadMoreHome.value = homeOverflowPool.isNotEmpty() || seedPool.isNotEmpty()
                }
            } catch (e: Exception) {
                hasLoadedHomeFeed = false
                _homeErrorMessage.value = e.message ?: "Failed to load personalized recommendations."
            } finally {
                _isHomeLoading.value = false
            }
        }
    }

    /**
     * Expands Home recommendations smoothly using cached overflow or fresh varied queries.
     */
    fun loadMoreHomeFeed() {
        if (_isHomeLoadingMore.value || _isHomeLoading.value) return

        viewModelScope.launch {
            _isHomeLoadingMore.value = true
            try {
                // 1. Drain buffered overflow items first for instant responsiveness
                if (homeOverflowPool.size >= 6) {
                    val nextBatch = homeOverflowPool.take(8)
                    repeat(nextBatch.size) { homeOverflowPool.removeAt(0) }
                    _tasteSectionTracks.value = _tasteSectionTracks.value + nextBatch
                    _canLoadMoreHome.value = true
                    return@launch
                }

                // 2. Fetch fresh varied queries from the discovery pool
                val seedPool = buildSeedPool(searchHistory.value, savedTracks.value, playlists.value, recentPlays.value)
                var queryBatch = buildVariedQueries(seedPool, desiredCount = 2)
                if (queryBatch.isEmpty() && seedPool.isNotEmpty()) {
                    usedHomeQueryKeys.clear()
                    queryBatch = buildVariedQueries(seedPool, desiredCount = 2)
                }

                val newBuckets = mutableListOf<List<OnlineTrack>>()
                if (homeOverflowPool.isNotEmpty()) {
                    newBuckets.add(homeOverflowPool.toList())
                    homeOverflowPool.clear()
                }

                if (queryBatch.isNotEmpty()) {
                    val fetched = queryBatch.map { (_, query) ->
                        async { searchService.searchMusic(query) }
                    }.awaitAll()

                    for (res in fetched) {
                        res.onSuccess { list ->
                            val fresh = list.filter { homeSeenVideoIds.add(it.videoId) }
                            if (fresh.isNotEmpty()) newBuckets.add(fresh)
                        }
                    }
                }

                val combined = interleaveLists(newBuckets).shuffled()
                val nextBatch = combined.take(8)
                homeOverflowPool.addAll(combined.drop(8))

                if (nextBatch.isNotEmpty()) {
                    _tasteSectionTracks.value = _tasteSectionTracks.value + nextBatch
                    _canLoadMoreHome.value = true
                } else {
                    _canLoadMoreHome.value = homeOverflowPool.isNotEmpty()
                }
            } finally {
                _isHomeLoadingMore.value = false
            }
        }
    }

    private fun interleaveLists(lists: List<List<OnlineTrack>>): List<OnlineTrack> {
        if (lists.isEmpty()) return emptyList()
        val maxLen = lists.maxOf { it.size }
        val output = mutableListOf<OnlineTrack>()
        for (idx in 0 until maxLen) {
            for (list in lists) {
                if (idx < list.size) {
                    output.add(list[idx])
                }
            }
        }
        return output
    }

    private fun cleanTrackSeed(title: String): String {
        return title
            .replace(Regex("""[\(\[].*?[\)\]]"""), " ")
            .replace(Regex("""\s+(?:feat\.?|ft\.?)\s+.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        suggestionJob?.cancel()

        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _searchSuggestions.value = emptyList()
            _showSuggestions.value = false
            return
        }

        suggestionJob = viewModelScope.launch {
            delay(280L)
            val suggestions = searchService.fetchSearchSuggestions(trimmed)
            _searchSuggestions.value = suggestions
            _showSuggestions.value = suggestions.isNotEmpty() && _searchQuery.value.trim().isNotEmpty()
        }
    }

    fun dismissSuggestions() {
        suggestionJob?.cancel()
        _showSuggestions.value = false
    }

    fun selectSuggestion(suggestion: String) {
        suggestionJob?.cancel()
        _showSuggestions.value = false
        _searchSuggestions.value = emptyList()
        performSearch(suggestion)
    }

    fun performSearch(query: String = _searchQuery.value) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        suggestionJob?.cancel()
        _showSuggestions.value = false
        _searchQuery.value = trimmed

        viewModelScope.launch {
            _isSearching.value = true
            _searchErrorMessage.value = null
            repository.addSearchQuery(trimmed)

            val result = searchService.searchMusic(trimmed)
            _isSearching.value = false
            result.onSuccess { tracks ->
                _searchResults.value = tracks
                if (tracks.isEmpty()) {
                    _searchErrorMessage.value = "No music videos found for \"$trimmed\""
                }
            }.onFailure { err ->
                _searchErrorMessage.value = err.message ?: "Failed to load results. Check network connection."
            }
        }
    }

    fun removeSearchHistory(query: String) {
        viewModelScope.launch {
            repository.removeSearchQuery(query)
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            repository.clearSearchHistory()
        }
    }

    fun toggleSaveTrack(track: OnlineTrack) {
        viewModelScope.launch {
            repository.toggleSaveTrack(track)
        }
    }

    fun isTrackSaved(videoId: String): Boolean {
        return savedTracks.value.any { it.videoId == videoId }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name)
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: OnlineTrack) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track)
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, videoId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, videoId)
        }
    }

    fun clearExtractionError() {
        _extractionErrorMessage.value = null
    }

    fun downloadTrackAsMp3(track: OnlineTrack) {
        AudioDownloadManager.startDownloadAsMp3(getApplication(), track)
    }

    // Audio stream extraction and playback routing via PlaybackManager
    fun playTrack(track: OnlineTrack) {
        viewModelScope.launch {
            val remote = PcRemoteManager.isActive.value
            Log.i(TAG, "playTrack tap videoId=${track.videoId} title=${track.title} pcRemote=$remote")
            if (remote) {
                PlaybackManager.presentOnlineTrackForRemote(track)
                val remoteResult = PcRemoteManager.playTrackOnPc(getApplication(), track)
                remoteResult.onFailure { error ->
                    val message = error.message ?: "Desktop unreachable"
                    Log.e(TAG, "PC remote play failed: $message", error)
                    _extractionErrorMessage.value = message
                }
                return@launch
            }
            _isExtracting.value = true
            _extractingTrackTitle.value = track.title
            _extractionErrorMessage.value = null

            val result = YouTubeStreamExtractor.extractAudioStreamUrl(track.videoId)
            _isExtracting.value = false

            result.onSuccess { streamUrl ->
                if (streamUrl.isBlank() || !streamUrl.startsWith("http")) {
                    val message = "Failed to extract a playable stream for ${track.title}"
                    Log.e(TAG, "$message url='$streamUrl'")
                    _extractionErrorMessage.value = message
                    return@onSuccess
                }
                Log.i(TAG, "Extracted stream for ${track.videoId}; starting ExoPlayer")
                PlaybackManager.playOnlineTrack(track, streamUrl)
            }.onFailure { error ->
                val message = error.message ?: "Failed to extract audio stream for ${track.title}"
                Log.e(TAG, "Online play extraction failed for ${track.videoId}: $message", error)
                _extractionErrorMessage.value = message
            }
        }
    }

    companion object {
        private const val TAG = "LunariaOnlinePlay"
    }
}
