package com.harmanibike.ridenavigator.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "ride_settings")

data class RideSettings(
    val bikeType: String = "MTB",
    val mapMode: String = "AUTO",
    val routeMode: String = "ALL_TERRAINS",
    val voiceEnabled: Boolean = true
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val bikeType = stringPreferencesKey("bike_type")
        val mapMode = stringPreferencesKey("map_mode")
        val routeMode = stringPreferencesKey("route_mode")
        val voiceEnabled = booleanPreferencesKey("voice_enabled")
    }

    val settings: Flow<RideSettings> = context.dataStore.data.map { prefs ->
        RideSettings(
            bikeType = prefs[Keys.bikeType] ?: "MTB",
            mapMode = prefs[Keys.mapMode] ?: "AUTO",
            routeMode = prefs[Keys.routeMode] ?: "ALL_TERRAINS",
            voiceEnabled = prefs[Keys.voiceEnabled] ?: true
        )
    }

    suspend fun saveBikeType(value: String) {
        context.dataStore.edit { it[Keys.bikeType] = value }
    }

    suspend fun saveMapMode(value: String) {
        context.dataStore.edit { it[Keys.mapMode] = value }
    }

    suspend fun saveRouteMode(value: String) {
        context.dataStore.edit { it[Keys.routeMode] = value }
    }

    suspend fun saveVoiceEnabled(value: Boolean) {
        context.dataStore.edit { it[Keys.voiceEnabled] = value }
    }
}
