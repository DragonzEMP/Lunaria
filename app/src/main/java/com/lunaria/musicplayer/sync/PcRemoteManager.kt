package com.lunaria.musicplayer.sync

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.lunaria.musicplayer.online.model.OnlineTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

object PcRemoteManager {

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pollJob: Job? = null
    private var appContext: Context? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val keyPcRemote = booleanPreferencesKey("pc_remote_active")
    private val keyDesktopName = stringPreferencesKey("pc_remote_desktop_name")

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _desktopName = MutableStateFlow<String?>(null)
    val desktopName: StateFlow<String?> = _desktopName.asStateFlow()

    private val _remoteState = MutableStateFlow<RemotePlaybackState?>(null)
    val remoteState: StateFlow<RemotePlaybackState?> = _remoteState.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
            scope.launch {
                restorePersisted()
            }
        }
    }

    private suspend fun restorePersisted() {
        val ctx = appContext ?: return
        val prefs = ctx.syncDataStore.data.firstOrNull() ?: return
        _isActive.value = prefs[keyPcRemote] == true
        _desktopName.value = prefs[keyDesktopName]
        if (_isActive.value) startPolling()
    }

    fun setActive(context: Context, active: Boolean) {
        init(context)
        // Flip immediately so a following Online Play tap cannot still see stale PC Remote state.
        _isActive.value = active
        if (!active) {
            stopPolling()
            _remoteState.value = null
            _lastError.value = null
        }
        scope.launch {
            val ctx = appContext ?: return@launch
            ctx.syncDataStore.edit { prefs ->
                prefs[keyPcRemote] = active
            }
            if (active) {
                refreshDesktopName()
                startPolling()
            }
        }
    }

    private suspend fun refreshDesktopName() {
        val ctx = appContext ?: return
        val repo = SyncRepository(ctx)
        val cfg = repo.getPairingConfig() ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("http://${cfg.host.trim()}:${cfg.port}/sync/ping")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching
                    val ping = gson.fromJson(resp.body?.string(), SyncPingResponse::class.java)
                    _desktopName.value = ping.deviceName
                    ctx.syncDataStore.edit { it[keyDesktopName] = ping.deviceName }
                }
            }
        }
    }

    fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                if (_isActive.value) {
                    pollOnce()
                }
                delay(1000)
            }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    private suspend fun pollOnce() {
        val ctx = appContext ?: return
        val cfg = withContext(Dispatchers.IO) { SyncRepository(ctx).getPairingConfig() }
        if (cfg == null) {
            _lastError.value = "Not paired with Desktop"
            return
        }
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("http://${cfg.host}:${cfg.port}/remote/state")
                    .header("Authorization", "Bearer ${cfg.token}")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val state = gson.fromJson(resp.body?.string(), RemotePlaybackState::class.java)
                    _remoteState.value = state
                    _lastError.value = null
                }
            }.onFailure { e ->
                _lastError.value = e.message ?: "Desktop unreachable"
            }
        }
    }

    suspend fun playTrackOnPc(context: Context, track: OnlineTrack): Result<Unit> =
        sendCommand(
            context,
            mapOf(
                "type" to "play_track",
                "track" to mapOf(
                    "videoId" to track.videoId,
                    "title" to track.title,
                    "artist" to track.channel,
                    "thumbnailUrl" to track.thumbnailUrl,
                    "duration" to 0,
                ),
            ),
        )

    suspend fun sendSimple(context: Context, type: String): Result<Unit> =
        sendCommand(context, mapOf("type" to type))

    suspend fun seek(context: Context, positionSec: Double): Result<Unit> =
        sendCommand(context, mapOf("type" to "seek", "positionSec" to positionSec))

    suspend fun setVolume(context: Context, volume: Float): Result<Unit> =
        sendCommand(context, mapOf("type" to "volume", "volume" to volume.toDouble()))

    suspend fun setShuffle(context: Context, enabled: Boolean): Result<Unit> =
        sendCommand(context, mapOf("type" to "shuffle", "enabled" to enabled))

    suspend fun setRepeat(context: Context, mode: String): Result<Unit> =
        sendCommand(context, mapOf("type" to "repeat", "mode" to mode))

    private suspend fun sendCommand(context: Context, body: Map<String, Any?>): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                init(context)
                val cfg = SyncRepository(context).getPairingConfig()
                    ?: error("Pair with Desktop first (Sync screen)")
                val req = Request.Builder()
                    .url("http://${cfg.host}:${cfg.port}/remote/command")
                    .header("Authorization", "Bearer ${cfg.token}")
                    .post(gson.toJson(body).toRequestBody(JSON))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error(unreachableMessage(resp.code))
                }
                pollOnce()
                Unit
            }.onFailure { e ->
                _lastError.value = e.message
            }
        }

    private fun unreachableMessage(code: Int): String =
        if (code == 401) "Pairing expired — re-enter PIN on phone"
        else "Desktop unreachable (HTTP $code). Check Wi‑Fi and Lunaria Desktop."

    private val JSON = "application/json; charset=utf-8".toMediaType()

    data class SyncPingResponse(val deviceName: String)

    data class RemoteTrack(
        val id: String,
        val videoId: String? = null,
        val title: String,
        val artist: String,
        val album: String? = null,
        val thumbnailUrl: String? = null,
        val duration: Double = 0.0,
        val source: String = "online",
    )

    data class RemotePlaybackState(
        val track: RemoteTrack? = null,
        val isPlaying: Boolean = false,
        val positionSec: Double = 0.0,
        val volume: Double = 0.85,
        val shuffle: Boolean = false,
        @SerializedName("repeatMode") val repeatMode: String = "off",
        val updatedAt: String? = null,
    )
}