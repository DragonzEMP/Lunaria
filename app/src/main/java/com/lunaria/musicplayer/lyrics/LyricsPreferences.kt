package com.lunaria.musicplayer.lyrics

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.firstOrNull

private val Context.lyricsDataStore: DataStore<Preferences> by preferencesDataStore(name = "lunaria_lyrics_prefs")

class LyricsPreferences(private val context: Context) {

    private val gson = Gson()
    private val keyOffsets = stringPreferencesKey("lyrics_offset_by_track")
    private val mapType = object : TypeToken<Map<String, Double>>() {}.type

    suspend fun offsetFor(trackKey: String): Long {
        if (trackKey.isBlank()) return 0L
        val prefs = context.lyricsDataStore.data.firstOrNull() ?: return 0L
        val json = prefs[keyOffsets] ?: return 0L
        return try {
            val map: Map<String, Double> = gson.fromJson(json, mapType) ?: emptyMap()
            LyricsRepository.clampOffset((map[trackKey] ?: 0.0).toLong())
        } catch (_: Exception) {
            0L
        }
    }

    suspend fun nudge(trackKey: String, deltaMs: Long): Long {
        if (trackKey.isBlank()) return 0L
        var next = 0L
        context.lyricsDataStore.edit { prefs ->
            val currentMap = try {
                val json = prefs[keyOffsets]
                if (json != null) gson.fromJson<Map<String, Double>>(json, mapType)?.toMutableMap() ?: mutableMapOf()
                else mutableMapOf()
            } catch (_: Exception) {
                mutableMapOf()
            }
            val current = (currentMap[trackKey] ?: 0.0).toLong()
            next = LyricsRepository.clampOffset(current + deltaMs)
            currentMap[trackKey] = next.toDouble()
            prefs[keyOffsets] = gson.toJson(currentMap)
        }
        return next
    }
}
