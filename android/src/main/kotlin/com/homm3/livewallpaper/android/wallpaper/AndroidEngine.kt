package com.homm3.livewallpaper.android.wallpaper

import android.content.Context
import android.content.res.Configuration
import com.badlogic.gdx.Application
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.android.AndroidWallpaperListener
import com.homm3.livewallpaper.BuildConfig
import com.homm3.livewallpaper.android.MainActivity
import com.homm3.livewallpaper.core.Engine
import com.homm3.livewallpaper.core.WallpaperPreferences
import kotlinx.coroutines.flow.Flow

class AndroidEngine(
    context: Context,
    prefs: Flow<WallpaperPreferences>,
) : Engine(
    prefs = prefs,
    onSettingsButtonClick = { _, _ -> context.startActivity(MainActivity.newTaskIntent(context)) },
    isDarkMode = {
        val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        nightMode == Configuration.UI_MODE_NIGHT_YES
    },
), AndroidWallpaperListener {

    override fun create() {
        if (BuildConfig.DEBUG) Gdx.app.logLevel = Application.LOG_DEBUG
        super.create()
        RunningEngine.register(this)
    }

    override fun dispose() {
        RunningEngine.unregister(this)
        super.dispose()
    }

    override fun offsetChange(
        xOffset: Float,
        yOffset: Float,
        xOffsetStep: Float,
        yOffsetStep: Float,
        xPixelOffset: Int,
        yPixelOffset: Int,
    ) {
        moveCameraByOffset(xOffset)
    }

    override fun previewStateChange(isPreview: Boolean) {}

    override fun iconDropped(x: Int, y: Int) {}
}
