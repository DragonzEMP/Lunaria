package com.lunaria.musicplayer.sync

import com.google.gson.annotations.SerializedName

/** Mirrors `packages/lunaria-core/src/sync.ts` — field names must match Desktop JSON 1:1. */
data class LunariaSyncDocument(
    @SerializedName("syncVersion") val syncVersion: Int = 1,
    @SerializedName("updatedAt") val updatedAt: String,
    @SerializedName("deviceId") val deviceId: String,
    @SerializedName("theme") val theme: SyncTheme,
    @SerializedName("eq") val eq: SyncEqState,
    @SerializedName("online") val online: SyncOnline,
    @SerializedName("localBookmarks") val localBookmarks: SyncLocalBookmarks,
)

data class SyncTheme(
    @SerializedName("paletteId") val paletteId: String,
    @SerializedName("visualizerStyle") val visualizerStyle: String,
)

data class SyncEqBand(
    @SerializedName("index") val index: Int,
    @SerializedName("centerFreqHz") val centerFreqHz: Int,
    @SerializedName("label") val label: String,
    @SerializedName("gainDb") val gainDb: Float,
)

data class SyncEqState(
    @SerializedName("enabled") val enabled: Boolean = true,
    @SerializedName("preset") val preset: String = "Electronic",
    @SerializedName("bands") val bands: List<SyncEqBand> = emptyList(),
    @SerializedName("preampGainDb") val preampGainDb: Float = 6f,
    @SerializedName("baselinePreampGainDb") val baselinePreampGainDb: Float = 6f,
    @SerializedName("autoPreampEnabled") val autoPreampEnabled: Boolean = true,
)

data class SyncOnlineTrack(
    @SerializedName("videoId") val videoId: String,
    @SerializedName("title") val title: String,
    @SerializedName("channel") val channel: String,
    @SerializedName("thumbnailUrl") val thumbnailUrl: String,
)

data class SyncRecentPlay(
    @SerializedName("videoId") val videoId: String,
    @SerializedName("title") val title: String,
    @SerializedName("channel") val channel: String,
    @SerializedName("thumbnailUrl") val thumbnailUrl: String,
    @SerializedName("playedAt") val playedAt: String = "",
)

data class SyncPlaylist(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("updatedAt") val updatedAt: String? = null,
    @SerializedName("tracks") val tracks: List<SyncOnlineTrack> = emptyList(),
)

data class SyncOnline(
    @SerializedName("searchHistory") val searchHistory: List<String> = emptyList(),
    @SerializedName("savedTracks") val savedTracks: List<SyncOnlineTrack> = emptyList(),
    @SerializedName("playlists") val playlists: List<SyncPlaylist> = emptyList(),
    @SerializedName("recentPlays") val recentPlays: List<SyncRecentPlay> = emptyList(),
)

data class SyncLocalBookmarks(
    @SerializedName("folderRoots") val folderRoots: List<String> = emptyList(),
)

data class SyncPingResponse(
    @SerializedName("deviceName") val deviceName: String,
    @SerializedName("syncVersion") val syncVersion: Int,
    @SerializedName("updatedAt") val updatedAt: String,
)

data class SyncPairRequest(
    @SerializedName("pin") val pin: String,
    @SerializedName("deviceName") val deviceName: String,
    @SerializedName("deviceId") val deviceId: String,
)

data class SyncPairResponse(
    @SerializedName("paired") val paired: Boolean,
    @SerializedName("token") val token: String,
)