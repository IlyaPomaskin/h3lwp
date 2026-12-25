package com.homm3.livewallpaper.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.homm3.livewallpaper.core.MapUpdateInterval
import com.homm3.livewallpaper.core.Scale
import com.homm3.livewallpaper.core.WallpaperPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private const val DATA_STORE_NAME = "wallpaper_preferences"

val Context.wallpaperDataStore: DataStore<Preferences> by preferencesDataStore(name = DATA_STORE_NAME)

class WallpaperPreferencesRepository(private val dataStore: DataStore<Preferences>) {

    val preferences: Flow<WallpaperPreferences> = dataStore.data
        .catch { exception ->
            if (exception !is IOException) throw exception
            emit(emptyPreferences())
        }
        .map(::toWallpaperPreferences)

    suspend fun setScale(scale: Scale) = edit { it[Keys.SCALE] = scale.value }

    suspend fun setMapUpdateInterval(interval: MapUpdateInterval) = edit { it[Keys.MAP_UPDATE_INTERVAL] = interval.value }

    suspend fun setLoadedMapCount(count: Int) = edit {
        require(count in WallpaperPreferences.loadedMapCounts)
        it[Keys.LOADED_MAP_COUNT] = count
    }

    suspend fun setUseScroll(useScroll: Boolean) = edit { it[Keys.USE_SCROLL] = useScroll }

    suspend fun setScrollStrength(strength: Float) = edit {
        require(strength in WallpaperPreferences.strengthRange)
        it[Keys.SCROLL_STRENGTH] = strength
    }

    suspend fun setUseLauncherZoom(useLauncherZoom: Boolean) = edit { it[Keys.USE_LAUNCHER_ZOOM] = useLauncherZoom }

    suspend fun setLauncherZoomStrength(strength: Float) = edit {
        require(strength in WallpaperPreferences.strengthRange)
        it[Keys.LAUNCHER_ZOOM_STRENGTH] = strength
    }

    suspend fun setBrightness(brightness: Float) = edit {
        require(brightness in WallpaperPreferences.brightnessRange)
        it[Keys.BRIGHTNESS] = brightness
    }

    private suspend fun edit(transform: (MutablePreferences) -> Unit) {
        dataStore.edit { transform(it) }
    }

    private fun toWallpaperPreferences(preferences: Preferences) = WallpaperPreferences(
        scale = Scale.fromInt(preferences[Keys.SCALE]),
        mapUpdateInterval = MapUpdateInterval.fromInt(preferences[Keys.MAP_UPDATE_INTERVAL]),
        loadedMapCount = preferences[Keys.LOADED_MAP_COUNT]?.takeIf { it in WallpaperPreferences.loadedMapCounts }
            ?: WallpaperPreferences.defaultLoadedMapCount,
        useScroll = preferences[Keys.USE_SCROLL] ?: WallpaperPreferences.defaultUseScroll,
        scrollStrength = preferences[Keys.SCROLL_STRENGTH]?.takeIf { it in WallpaperPreferences.strengthRange }
            ?: WallpaperPreferences.defaultScrollStrength,
        useLauncherZoom = preferences[Keys.USE_LAUNCHER_ZOOM] ?: WallpaperPreferences.defaultUseLauncherZoom,
        launcherZoomStrength = preferences[Keys.LAUNCHER_ZOOM_STRENGTH]?.takeIf { it in WallpaperPreferences.strengthRange }
            ?: WallpaperPreferences.defaultLauncherZoomStrength,
        brightness = preferences[Keys.BRIGHTNESS]?.takeIf { it in WallpaperPreferences.brightnessRange }
            ?: WallpaperPreferences.defaultBrightness,
    )

    private object Keys {
        val USE_SCROLL = booleanPreferencesKey("use_scroll")
        val SCROLL_STRENGTH = floatPreferencesKey("scroll_strength")
        val USE_LAUNCHER_ZOOM = booleanPreferencesKey("use_launcher_zoom")
        val LAUNCHER_ZOOM_STRENGTH = floatPreferencesKey("launcher_zoom_strength")
        val SCALE = intPreferencesKey("scale")
        val BRIGHTNESS = floatPreferencesKey("brightness")
        val LOADED_MAP_COUNT = intPreferencesKey("loaded_map_count")
        val MAP_UPDATE_INTERVAL = intPreferencesKey("map_update_interval")
    }
}
