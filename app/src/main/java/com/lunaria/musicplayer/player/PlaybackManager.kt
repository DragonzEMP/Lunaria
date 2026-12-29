package com.lunaria.musicplayer.player

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.lunaria.musicplayer.domain.model.AudioTrack
import com.lunaria.musicplayer.online.model.OnlineTrack
import com.lunaria.musicplayer.sync.PcRemoteManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Singleton Audio Playback Controller managing ExoPlayer lifecycle and state across the UI.
 */
object PlaybackManager {

    private const val TAG = "LunariaPlayback"
    private const val STREAM_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    private var exoPlayer: ExoPlayer? = null
    private var appContext: Context? = null
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private val mainHandler = Handler(Looper.getMainLooper())
    private var progressJob: Job? = null
    private var lastVisualizerMediaId: String? = null

    private val _currentTrack = MutableStateFlow<AudioTrack?>(null)
    val currentTrack: StateFlow<AudioTrack?> = _currentTrack.asStateFlow()

    private val _currentOnlineTrack = MutableStateFlow<OnlineTrack?>(null)
    val currentOnlineTrack: StateFlow<OnlineTrack?> = _currentOnlineTrack.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _playlist = MutableStateFlow<List<AudioTrack>>(emptyList())
    val playlist: StateFlow<List<AudioTrack>> = _playlist.asStateFlow()

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _isShuffle = MutableStateFlow(false)
    val isShuffle: StateFlow<Boolean> = _isShuffle.asStateFlow()

    // 0: Off, 1: Repeat All, 2: Repeat One
    private val _repeatMode = MutableStateFlow(1)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _volume = MutableStateFlow(1.0f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    fun getAudioSessionId(): Int = exoPlayer?.audioSessionId ?: 0

    private fun hasRecordAudioPermission(): Boolean {
        val ctx = appContext ?: return false
        return ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun syncAudioEffectsAndVisualizer(sessionId: Int, forceVisualizerReattach: Boolean = false) {
        if (sessionId <= 0) return
        AudioFxManager.attachToAudioSession(sessionId)
        val hasPerm = hasRecordAudioPermission()
        VisualizerManager.attachToAudioSession(
            audioSessionId = sessionId,
            hasPermission = hasPerm,
            forceReattach = forceVisualizerReattach
        )
        VisualizerManager.setPlaybackActive(exoPlayer?.isPlaying == true || _isPlaying.value)
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    fun initialize(context: Context) {
        appContext = context.applicationContext
        PcRemoteManager.init(context)
        if (exoPlayer != null) return

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(STREAM_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(20_000)

        val dataSourceFactory = DefaultDataSource.Factory(context.applicationContext, httpFactory)

        exoPlayer = ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(context.applicationContext)
                    .setDataSourceFactory(dataSourceFactory)
            )
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                setAudioAttributes(audioAttributes, true)
                volume = 1.0f
                repeatMode = when (_repeatMode.value) {
                    2 -> Player.REPEAT_MODE_ONE
                    1 -> Player.REPEAT_MODE_ALL
                    else -> Player.REPEAT_MODE_OFF
                }
                shuffleModeEnabled = _isShuffle.value
                addListener(object : Player.Listener {
                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        syncAudioEffectsAndVisualizer(audioSessionId, forceVisualizerReattach = true)
                    }

                    override fun onIsPlayingChanged(playing: Boolean) {
                        _isPlaying.value = playing
                        if (playing) {
                            val sessionId = audioSessionId
                            if (sessionId > 0) {
                                syncAudioEffectsAndVisualizer(sessionId)
                            }
                            VisualizerManager.setPlaybackActive(true)
                            startProgressUpdates()
                        } else {
                            VisualizerManager.setPlaybackActive(false)
                            stopProgressUpdates()
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "ExoPlayer error: ${error.errorCodeName} ${error.message}", error)
                        showToast("Couldn't play this stream: ${error.message ?: error.errorCodeName}")
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            _durationMs.value = duration.coerceAtLeast(0L)
                            val mediaId = currentMediaItem?.mediaId
                            val mediaChanged = mediaId != null && mediaId != lastVisualizerMediaId
                            if (mediaChanged) {
                                lastVisualizerMediaId = mediaId
                            }
                            syncAudioEffectsAndVisualizer(audioSessionId, forceVisualizerReattach = mediaChanged)
                        } else if (playbackState == Player.STATE_ENDED) {
                            if (_repeatMode.value != 0) {
                                skipToNext()
                            }
                        }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val currentIdx = currentMediaItemIndex
                        _currentIndex.value = currentIdx
                        val list = _playlist.value
                        if (currentIdx in list.indices) {
                            _currentTrack.value = list[currentIdx]
                        }
                        val mediaId = mediaItem?.mediaId
                        if (mediaId != null && mediaId != lastVisualizerMediaId) {
                            lastVisualizerMediaId = mediaId
                            if (audioSessionId > 0) {
                                syncAudioEffectsAndVisualizer(audioSessionId, forceVisualizerReattach = true)
                            }
                        }
                    }
                })

                val initialSessionId = audioSessionId
                if (initialSessionId > 0) {
                    syncAudioEffectsAndVisualizer(initialSessionId)
                }
            }
    }

    fun playTrack(track: AudioTrack, newPlaylist: List<AudioTrack> = listOf(track)) {
        val player = exoPlayer ?: return
        _currentOnlineTrack.value = null
        _playlist.value = newPlaylist
        val index = newPlaylist.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        _currentIndex.value = index
        _currentTrack.value = track

        val mediaItems = newPlaylist.map { t ->
            val metadata = androidx.media3.common.MediaMetadata.Builder()
                .setTitle(t.title)
                .setArtist(t.artist)
                .setAlbumTitle(t.album)
                .setArtworkUri(t.albumArtUri)
                .build()

            MediaItem.Builder()
                .setUri(t.uri)
                .setMediaId(t.id.toString())
                .setMediaMetadata(metadata)
                .build()
        }

        player.setMediaItems(mediaItems, index, 0L)
        player.prepare()
        player.play()
    }

    /**
     * Surfaces an online track in the phone UI (Now Playing / mini-player) while
     * audio is actually playing on Desktop. Does not start local ExoPlayer.
     */
    fun presentOnlineTrackForRemote(track: OnlineTrack) {
        _currentOnlineTrack.value = track
        val artworkUri = if (track.thumbnailUrl.isNotBlank()) Uri.parse(track.thumbnailUrl) else null
        val audioTrack = AudioTrack(
            id = track.videoId.hashCode().toLong(),
            title = track.title,
            artist = track.channel,
            album = "YouTube Music",
            duration = track.durationMs.coerceAtLeast(0L),
            uri = Uri.EMPTY,
            albumArtUri = artworkUri,
            folderName = "Desktop",
            format = "STREAM",
            bitrate = "PC",
            sampleRate = "Desktop",
        )
        _playlist.value = listOf(audioTrack)
        _currentIndex.value = 0
        _currentTrack.value = audioTrack
        exoPlayer?.pause()
    }

    fun playOnlineTrack(track: OnlineTrack, streamUrl: String) {
        if (exoPlayer == null) {
            appContext?.let { initialize(it) }
        }
        val player = exoPlayer
        if (player == null) {
            Log.e(TAG, "playOnlineTrack aborted: ExoPlayer is not initialized")
            showToast("Player is not ready. Restart Lunaria and try again.")
            return
        }
        if (PcRemoteManager.isActive.value) {
            Log.i(TAG, "playOnlineTrack routing to Desktop for ${track.videoId}")
            presentOnlineTrackForRemote(track)
            val ctx = appContext
            if (ctx != null) {
                scope.launch {
                    PcRemoteManager.playTrackOnPc(ctx, track)
                }
            }
            return
        }
        if (streamUrl.isBlank() || !streamUrl.startsWith("http")) {
            Log.e(TAG, "playOnlineTrack got invalid stream URL for ${track.videoId}: '$streamUrl'")
            showToast("Couldn't play ${track.title}: invalid stream URL")
            return
        }

        Log.i(TAG, "Starting local online playback for ${track.videoId} host=${Uri.parse(streamUrl).host}")
        _currentOnlineTrack.value = track

        // Automatically turn EQ OFF by default in online mode unless user manually enabled it during this session
        if (!AudioFxManager.userManuallyEnabledEqInOnline) {
            AudioFxManager.setEnabled(false)
            AudioFxManager.setPreampGain(AudioFxManager.BASELINE_PREAMP_GAIN_MB)
            setMasterVolume(1.0f)
        }

        val artworkUri = if (track.thumbnailUrl.isNotBlank()) Uri.parse(track.thumbnailUrl) else null
        val streamUri = Uri.parse(streamUrl)

        val audioTrack = AudioTrack(
            id = track.videoId.hashCode().toLong(),
            title = track.title,
            artist = track.channel,
            album = "YouTube Music",
            duration = track.durationMs.coerceAtLeast(0L),
            uri = streamUri,
            albumArtUri = artworkUri,
            folderName = "Online Stream",
            format = "M4A/OPUS",
            bitrate = "Adaptive"
        )

        _playlist.value = listOf(audioTrack)
        _currentIndex.value = 0
        _currentTrack.value = audioTrack

        val metadata = androidx.media3.common.MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.channel)
            .setAlbumTitle("YouTube Music")
            .setArtworkUri(artworkUri)
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(streamUri)
            .setMediaId(track.videoId)
            .setMediaMetadata(metadata)
            .build()

        val localVolume = _volume.value.let { if (it <= 0.01f) 1.0f else it }
        player.volume = localVolume
        player.setMediaItem(mediaItem, 0L)
        player.prepare()
        player.playWhenReady = true
        player.play()
    }

    fun pause() {
        exoPlayer?.pause()
    }

    private fun dispatchRemote(type: String, block: suspend (Context) -> Unit = { PcRemoteManager.sendSimple(it, type) }) {
        if (!PcRemoteManager.isActive.value) return
        val ctx = appContext ?: return
        scope.launch { block(ctx) }
    }

    fun togglePlayPause() {
        if (PcRemoteManager.isActive.value) {
            dispatchRemote("toggle")
            return
        }
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (_currentTrack.value != null) {
                player.play()
            }
        }
    }

    fun skipToNext() {
        if (PcRemoteManager.isActive.value) {
            dispatchRemote("next")
            return
        }
        val player = exoPlayer ?: return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else {
            val list = _playlist.value
            if (list.isNotEmpty() && _repeatMode.value == 1) {
                val nextIdx = if (_isShuffle.value) {
                    list.indices.random()
                } else {
                    0
                }
                player.seekTo(nextIdx, 0L)
            }
        }
    }

    fun skipToPrevious() {
        if (PcRemoteManager.isActive.value) {
            dispatchRemote("prev")
            return
        }
        val player = exoPlayer ?: return
        if (player.currentPosition > 3000L) {
            player.seekTo(0)
            return
        }
        if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else {
            val list = _playlist.value
            if (list.isNotEmpty()) {
                val prevIdx = list.size - 1
                player.seekTo(prevIdx, 0L)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        if (PcRemoteManager.isActive.value) {
            val ctx = appContext
            if (ctx != null) {
                scope.launch { PcRemoteManager.seek(ctx, positionMs / 1000.0) }
            }
            return
        }
        val player = exoPlayer ?: return
        player.seekTo(positionMs.coerceIn(0L, _durationMs.value))
        _currentPositionMs.value = positionMs
    }

    fun seekForward(deltaMs: Long = 10000L) {
        if (PcRemoteManager.isActive.value) {
            val ctx = appContext ?: return
            val current = PcRemoteManager.remoteState.value?.positionSec ?: 0.0
            scope.launch { PcRemoteManager.seek(ctx, current + deltaMs / 1000.0) }
            return
        }
        val player = exoPlayer ?: return
        val newPos = (player.currentPosition + deltaMs).coerceAtMost(player.duration)
        player.seekTo(newPos)
    }

    fun seekBackward(deltaMs: Long = 10000L) {
        if (PcRemoteManager.isActive.value) {
            val ctx = appContext ?: return
            val current = PcRemoteManager.remoteState.value?.positionSec ?: 0.0
            scope.launch { PcRemoteManager.seek(ctx, (current - deltaMs / 1000.0).coerceAtLeast(0.0)) }
            return
        }
        val player = exoPlayer ?: return
        val newPos = (player.currentPosition - deltaMs).coerceAtLeast(0L)
        player.seekTo(newPos)
    }

    fun toggleShuffle() {
        if (PcRemoteManager.isActive.value) {
            val ctx = appContext
            val enabled = !_isShuffle.value
            _isShuffle.value = enabled
            if (ctx != null) {
                scope.launch { PcRemoteManager.setShuffle(ctx, enabled) }
            }
            return
        }
        val newShuffle = !_isShuffle.value
        _isShuffle.value = newShuffle
        exoPlayer?.shuffleModeEnabled = newShuffle
    }

    fun cycleRepeatMode() {
        if (PcRemoteManager.isActive.value) {
            val ctx = appContext
            val nextMode = (_repeatMode.value + 1) % 3
            _repeatMode.value = nextMode
            val mode = when (nextMode) {
                2 -> "one"
                1 -> "all"
                else -> "off"
            }
            if (ctx != null) {
                scope.launch { PcRemoteManager.setRepeat(ctx, mode) }
            }
            return
        }
        val nextMode = (_repeatMode.value + 1) % 3
        _repeatMode.value = nextMode
        exoPlayer?.repeatMode = when (nextMode) {
            2 -> Player.REPEAT_MODE_ONE
            1 -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setMasterVolume(volume: Float) {
        val v = volume.coerceIn(0.0f, 1.0f)
        _volume.value = v
        if (PcRemoteManager.isActive.value) {
            val ctx = appContext
            if (ctx != null) {
                scope.launch { PcRemoteManager.setVolume(ctx, v) }
            }
            return
        }
        exoPlayer?.volume = v
    }

    fun getMasterVolume(): Float = _volume.value

    private fun showToast(message: String) {
        val ctx = appContext ?: return
        mainHandler.post {
            Toast.makeText(ctx, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                exoPlayer?.let { player ->
                    _currentPositionMs.value = player.currentPosition.coerceAtLeast(0L)
                    if (player.duration > 0) {
                        _durationMs.value = player.duration
                    }
                }
                delay(100)
            }
        }
    }

    private fun stopProgressUpdates() {
        progressJob?.cancel()
        progressJob = null
    }
}

