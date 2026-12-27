package com.lunaria.musicplayer.player

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

val Context.eqDataStore: DataStore<Preferences> by preferencesDataStore(name = "lunaria_eq_prefs")

object EqPreferences {
    private val KEY_ENABLED = booleanPreferencesKey("eq_enabled")
    private val KEY_PRESET = stringPreferencesKey("eq_preset")
    private val KEY_BANDS_MB = stringPreferencesKey("eq_bands_mb")
    private val KEY_PREAMP_MB = intPreferencesKey("eq_preamp_mb")

    private val gson = Gson()
    private var store: DataStore<Preferences>? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun initialize(context: Context) {
        store = context.applicationContext.eqDataStore
        scope.launch { restoreToAudioFx() }
    }

    suspend fun restoreToAudioFx() {
        val prefs = store?.data?.firstOrNull() ?: return
        val enabled = prefs[KEY_ENABLED] ?: true
        val preset = prefs[KEY_PRESET] ?: "Electronic"
        val preamp = prefs[KEY_PREAMP_MB] ?: AudioFxManager.BASELINE_PREAMP_GAIN_MB
        val bandsJson = prefs[KEY_BANDS_MB]

        AudioFxManager.restorePersistedState(
            enabled = enabled,
            preset = preset,
            preampMb = preamp,
            bandsMb = bandsJson?.let { gson.fromJson(it, IntArray::class.java)?.toList() },
        )
    }

    fun persistFromAudioFx() {
        val ds = store ?: return
        scope.launch {
            val bands = AudioFxManager.bands.value.map { it.levelMb }.toIntArray()
            ds.edit { prefs ->
                prefs[KEY_ENABLED] = AudioFxManager.isEnabled.value
                prefs[KEY_PRESET] = AudioFxManager.currentPreset.value
                prefs[KEY_PREAMP_MB] = AudioFxManager.preampGainMb.value
                prefs[KEY_BANDS_MB] = gson.toJson(bands)
            }
        }
    }
}