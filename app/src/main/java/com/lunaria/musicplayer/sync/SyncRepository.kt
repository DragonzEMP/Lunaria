package com.lunaria.musicplayer.sync

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.lunaria.musicplayer.online.OnlineRepository
import com.lunaria.musicplayer.player.AudioFxManager
import com.lunaria.musicplayer.player.EqPreferences
import com.lunaria.musicplayer.player.VisualizerStyle
import com.lunaria.musicplayer.ui.theme.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.util.concurrent.TimeUnit

val Context.syncDataStore: DataStore<Preferences> by preferencesDataStore(name = "lunaria_sync_prefs")

class SyncRepository(private val context: Context) {

    private val gson = Gson()
    private val onlineRepository = OnlineRepository(context)
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val keyHost = stringPreferencesKey("sync_host")
    private val keyPort = stringPreferencesKey("sync_port")
    private val keyToken = stringPreferencesKey("sync_token")
    private val keyAndroidDeviceId = stringPreferencesKey("sync_android_device_id")
    private val keyLastSync = stringPreferencesKey("sync_last_at")

    suspend fun getPairingConfig(): PairingConfig? {
        val prefs = context.syncDataStore.data.firstOrNull() ?: return null
        val host = prefs[keyHost] ?: return null
        val port = prefs[keyPort]?.toIntOrNull() ?: DEFAULT_PORT
        val token = prefs[keyToken] ?: return null
        return PairingConfig(host, port, token)
    }

    suspend fun savePairing(host: String, port: Int, pin: String, deviceName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val deviceId = resolveAndroidDeviceId()
                val base = baseUrl(host, port)
                val body = SyncPairRequest(pin.trim(), deviceName, deviceId)
                val req = Request.Builder()
                    .url("$base/sync/pair")
                    .post(gson.toJson(body).toRequestBody(JSON))
                    .build()
                val resp = client.newCall(req).execute()
                if (!resp.isSuccessful) error("Pair failed (${resp.code})")
                val parsed = gson.fromJson(resp.body?.string(), SyncPairResponse::class.java)
                if (!parsed.paired) error("Pair rejected")
                context.syncDataStore.edit { prefs ->
                    prefs[keyHost] = host.trim()
                    prefs[keyPort] = port.toString()
                    prefs[keyToken] = parsed.token
                }
                Unit
            }
        }

    suspend fun syncNow(): Result<Instant> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = getPairingConfig() ?: error("Not paired")
            val token = cfg.token
            val base = baseUrl(cfg.host, cfg.port)

            val pullReq = Request.Builder()
                .url("$base/sync/pull")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            val pullResp = client.newCall(pullReq).execute()
            if (!pullResp.isSuccessful) error(unreachableMessage(pullResp.code))
            val remote = gson.fromJson(pullResp.body?.string(), LunariaSyncDocument::class.java)

            val local = buildLocalDocument()
            val merged = SyncMerge.merge(local, remote)

            val pushReq = Request.Builder()
                .url("$base/sync/push")
                .header("Authorization", "Bearer $token")
                .post(gson.toJson(merged).toRequestBody(JSON))
                .build()
            val pushResp = client.newCall(pushReq).execute()
            if (!pushResp.isSuccessful) error(unreachableMessage(pushResp.code))
            val finalDoc = gson.fromJson(pushResp.body?.string(), LunariaSyncDocument::class.java)

            applyDocumentToDevice(finalDoc)
            val now = Instant.now()
            context.syncDataStore.edit { prefs ->
                prefs[keyLastSync] = now.toString()
            }
            now
        }
    }

    suspend fun getLastSyncAt(): String? {
        val prefs = context.syncDataStore.data.firstOrNull()
        return prefs?.get(keyLastSync)
    }

    suspend fun clearPairing() {
        context.syncDataStore.edit { it.clear() }
    }

    private suspend fun buildLocalDocument(): LunariaSyncDocument {
        val snap = onlineRepository.snapshotForSync()
        val history = snap.history
        val saved = snap.saved
        val playlists = snap.playlists
        val recents = snap.recentPlays
        val paletteId = ThemeManager.Presets.firstOrNull { it.title == ThemeManager.currentTheme.value.paletteName }?.id
            ?: "celestial"
        val vis = ThemeManager.visualizerStyle.value.id
        val bands = AudioFxManager.bands.value
        return LunariaSyncDocument(
            syncVersion = 1,
            updatedAt = Instant.now().toString(),
            deviceId = resolveAndroidDeviceId(),
            theme = SyncTheme(paletteId, vis),
            eq = SyncEqState(
                enabled = AudioFxManager.isEnabled.value,
                preset = mapPresetToSync(AudioFxManager.currentPreset.value),
                bands = bands.map {
                    SyncEqBand(it.index, it.centerFreqHz, it.displayFrequency, it.levelDb)
                },
                preampGainDb = AudioFxManager.preampGainMb.value / 100f,
                baselinePreampGainDb = AudioFxManager.BASELINE_PREAMP_GAIN_MB / 100f,
                autoPreampEnabled = true,
            ),
            online = SyncOnline(
                searchHistory = history,
                savedTracks = saved.map { SyncOnlineTrack(it.videoId, it.title, it.channel, it.thumbnailUrl) },
                playlists = playlists.map {
                    SyncPlaylist(
                        it.id,
                        it.name,
                        it.updatedAt ?: Instant.now().toString(),
                        it.tracks.map { t -> SyncOnlineTrack(t.videoId, t.title, t.channel, t.thumbnailUrl) },
                    )
                },
                recentPlays = recents.map {
                    SyncRecentPlay(it.videoId, it.title, it.channel, it.thumbnailUrl, it.playedAt)
                },
            ),
            localBookmarks = SyncLocalBookmarks(folderRoots = emptyList()),
        )
    }

    private suspend fun applyDocumentToDevice(doc: LunariaSyncDocument) {
        onlineRepository.applySyncOnline(doc.online)
        ThemeManager.Presets.firstOrNull { it.id == doc.theme.paletteId }?.let {
            ThemeManager.applyPalette(it)
        }
        ThemeManager.setVisualizerStyle(VisualizerStyle.fromId(doc.theme.visualizerStyle))
        val preset = when (doc.eq.preset) {
            "Vocal" -> "Vocal Boost"
            else -> doc.eq.preset
        }
        val bandsMb = if (doc.eq.bands.size == 8) {
            doc.eq.bands.map { (it.gainDb * 100f).toInt() }
        } else {
            null
        }
        AudioFxManager.restorePersistedState(
            enabled = doc.eq.enabled,
            preset = preset,
            preampMb = (doc.eq.preampGainDb * 100f).toInt(),
            bandsMb = bandsMb,
        )
        EqPreferences.persistFromAudioFx()
    }

    private suspend fun resolveAndroidDeviceId(): String {
        val prefs = context.syncDataStore.data.firstOrNull()
        prefs?.get(keyAndroidDeviceId)?.let { return it }
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        val id = "android-${androidId ?: Build.MODEL}"
        context.syncDataStore.edit { it[keyAndroidDeviceId] = id }
        return id
    }

    private fun mapPresetToSync(name: String): String = when (name) {
        "Vocal Boost" -> "Vocal"
        else -> name
    }

    private fun baseUrl(host: String, port: Int) = "http://${host.trim()}:$port"

    private fun unreachableMessage(code: Int): String =
        if (code == 401) "Pairing expired — re-enter PIN on phone"
        else "Desktop unreachable (HTTP $code). Use same Wi‑Fi and check server is running."

    data class PairingConfig(val host: String, val port: Int, val token: String)

    companion object {
        const val DEFAULT_PORT = 4786
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}