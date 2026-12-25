package com.homm3.livewallpaper.android

import android.app.Application
import android.content.Context
import com.homm3.livewallpaper.android.data.GameDataInstallCoordinator
import com.homm3.livewallpaper.android.data.GameDataRepository
import com.homm3.livewallpaper.android.data.MapsRepository
import com.homm3.livewallpaper.android.data.WallpaperPreferencesRepository
import com.homm3.livewallpaper.android.data.wallpaperDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class H3WallpaperApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}

class AppContainer(context: Context) {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val preferencesRepository = WallpaperPreferencesRepository(context.wallpaperDataStore)
    val mapsRepository = MapsRepository(context)
    val gameDataRepository = GameDataRepository(context, onGameDataChanged = mapsRepository::reloadFromDisk)
    val gameDataInstallCoordinator = GameDataInstallCoordinator(gameDataRepository, applicationScope)
}

val Context.appContainer: AppContainer
    get() = (applicationContext as H3WallpaperApplication).container
