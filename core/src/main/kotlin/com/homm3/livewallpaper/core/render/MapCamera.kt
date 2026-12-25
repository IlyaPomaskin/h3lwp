package com.homm3.livewallpaper.core.render

import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.math.Vector2
import com.homm3.livewallpaper.core.GameConfig
import com.homm3.livewallpaper.core.WallpaperPreferences
import kotlin.random.Random

class MapCamera : OrthographicCamera() {
    private val cameraPoint = Vector2()
    private var scrollOffset = 0f
    private var launcherZoom = 0f

    /** Share of [GameConfig.MAX_SCROLL_OFFSET] the camera moves across all home screen pages, in 0..1. */
    var scrollStrength = WallpaperPreferences.defaultScrollStrength
        set(value) {
            field = value.coerceIn(WallpaperPreferences.strengthRange)
            applyScrollOffset()
        }

    /** Share of [MAX_LAUNCHER_ZOOM_OUT] applied when the launcher fully zooms out, in 0..1. */
    var launcherZoomStrength = WallpaperPreferences.defaultLauncherZoomStrength
        set(value) {
            field = value.coerceIn(WallpaperPreferences.strengthRange)
            applyLauncherZoom()
        }

    init {
        setToOrtho(true)
    }

    fun randomizePosition(mapSize: Int) {
        val mapSizePixels = mapSize * GameConfig.TILE_SIZE
        val rightBottomPadding = GameConfig.TILE_SIZE

        val halfWidth = viewportWidth / 2
        val xStart = halfWidth
        val xEnd = mapSizePixels - halfWidth - rightBottomPadding
        val nextCameraX = xStart + Random.nextFloat() * (xEnd - xStart).coerceAtLeast(0f)

        val halfHeight = viewportHeight / 2
        val yStart = halfHeight
        val yEnd = mapSizePixels - halfHeight - rightBottomPadding
        val nextCameraY = yStart + Random.nextFloat() * (yEnd - yStart).coerceAtLeast(0f)

        cameraPoint.set(nextCameraX, nextCameraY)
        position.set(cameraPoint, 0f)
        applyScrollOffset()
        update()
    }

    fun moveByScrollOffset(offset: Float) {
        scrollOffset = offset
        applyScrollOffset()
    }

    /** Zooms out as the launcher's [launcherZoom] goes from 0 (home) to 1 (shade or app drawer open). */
    fun setLauncherZoom(launcherZoom: Float) {
        this.launcherZoom = launcherZoom.coerceIn(0f, 1f)
        applyLauncherZoom()
    }

    private fun applyScrollOffset() {
        position.x = cameraPoint.x + scrollOffset * scrollStrength * GameConfig.MAX_SCROLL_OFFSET
    }

    private fun applyLauncherZoom() {
        zoom = 1f + launcherZoom * launcherZoomStrength * MAX_LAUNCHER_ZOOM_OUT
    }

    companion object {
        const val MAX_LAUNCHER_ZOOM_OUT = 0.2f
    }
}
