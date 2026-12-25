package com.homm3.livewallpaper.core.screen

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.maps.tiled.TiledMap
import com.badlogic.gdx.utils.viewport.ScreenViewport
import com.homm3.livewallpaper.core.Engine
import com.homm3.livewallpaper.core.GameConfig
import com.homm3.livewallpaper.core.MapUpdateInterval
import com.homm3.livewallpaper.core.Scale
import com.homm3.livewallpaper.core.WallpaperPreferences
import com.homm3.livewallpaper.core.assets.SpriteSet
import com.homm3.livewallpaper.core.defs.TerrainDef
import com.homm3.livewallpaper.core.input.CameraInputProcessor
import com.homm3.livewallpaper.core.input.ZoomAction
import com.homm3.livewallpaper.core.input.panByScreenFraction
import com.homm3.livewallpaper.core.input.panByTiles
import com.homm3.livewallpaper.core.input.zoom
import com.homm3.livewallpaper.core.map.GameMap
import com.homm3.livewallpaper.core.render.AnimationClock
import com.homm3.livewallpaper.core.render.AnimationTicker
import com.homm3.livewallpaper.core.render.DebugCapture
import com.homm3.livewallpaper.core.render.MapCamera
import com.homm3.livewallpaper.core.render.PaletteSpriteBatch
import com.homm3.livewallpaper.core.render.PaletteTiledMapRenderer
import com.homm3.livewallpaper.core.render.RenderStats
import com.homm3.livewallpaper.core.render.RenderingDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import ktx.app.KtxScreen
import ktx.app.clearScreen
import ktx.async.KtxAsync
import ktx.log.logger
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/** Shows one [GameMap] at a time out of the maps handed to [setMaps]. */
class GameScreen(
    private val currentSpriteSet: () -> SpriteSet?,
    private val camera: MapCamera,
    private val prefs: Flow<WallpaperPreferences>,
    private val onLoadedMapCountChanged: (Int) -> Unit = {},
    private val onSwitchThresholdReached: () -> Unit = {},
    private val isDarkMode: () -> Boolean = { false },
) : KtxScreen {

    private val viewport = ScreenViewport(camera)
    private val spriteBatch = PaletteSpriteBatch(size = 1000) { currentSpriteSet()?.paletteTexture() }
    private val emptyTiledMap = TiledMap()
    private val renderer = PaletteTiledMapRenderer(emptyTiledMap, spriteBatch)
    private val animationTicker = AnimationTicker()
    private val inputProcessor = CameraInputProcessor(viewport).apply {
        onEnter = { randomizeVisibleMapPart(force = true) }
    }
    private val renderStats = RenderStats()
    private val debugCapture = DebugCapture()
    private var mapUpdateInterval = 0f
    private var lastMapUpdateTime = 0L
    private var maps = emptyMap<String, List<GameMap>>()
    private var currentMap: GameMap? = null
    private var prefsJob: Job? = null
    private var mapSwitchCount = 0

    val currentMapName: String? get() = currentMap?.fileName
    val isUndergroundShown: Boolean get() = currentMap?.isUnderground ?: false
    val zoom: Float get() = viewport.unitsPerPixel

    /** Replaces the maps to pick from. Keeps showing the current map until the next switch even when it isn't among [maps]. */
    fun setMaps(maps: Map<String, List<GameMap>>) {
        this.maps = maps
    }

    /** Drops all maps and stops showing the current one, e.g. before its sprite set is disposed. */
    fun clearMaps() {
        maps = emptyMap()
        currentMap = null
        renderer.map = emptyTiledMap
    }

    /** Shows the surface of [fileName] from a random camera position. */
    fun showMap(fileName: String) {
        val map = maps[fileName]?.firstOrNull { !it.isUnderground } ?: return
        showFromRandomPosition(map)
    }

    fun toggleUnderground() {
        val current = currentMap ?: return
        val counterpart = maps[current.fileName]?.firstOrNull { it.isUnderground != current.isUnderground } ?: return
        showFromRandomPosition(counterpart)
    }

    fun panByTiles(dx: Int, dy: Int) {
        viewport.panByTiles(dx, dy)
        applyCameraChange()
    }

    fun panByScreenFraction(fractionX: Float, fractionY: Float) {
        viewport.panByScreenFraction(fractionX, fractionY)
        applyCameraChange()
    }

    fun applyZoom(action: ZoomAction) {
        viewport.zoom(action)
        applyCameraChange()
    }

    private fun applyCameraChange() {
        viewport.update(Gdx.graphics.width, Gdx.graphics.height)
        Gdx.graphics.requestRendering()
    }

    init {
        if (Gdx.app.type == com.badlogic.gdx.Application.ApplicationType.Desktop) {
            Gdx.input.inputProcessor = inputProcessor
        }
    }

    override fun show() {
        if (Gdx.app.type == com.badlogic.gdx.Application.ApplicationType.Desktop) {
            Gdx.input.inputProcessor = inputProcessor
        }
        prefsJob = KtxAsync.launch(RenderingDispatcher, start = CoroutineStart.UNDISPATCHED) {
            prefs.collect {
                renderer.brightness = it.brightness
                setUnitsPerPixelByScale(it.scale)
                setMapUpdateInterval(it.mapUpdateInterval)
                onLoadedMapCountChanged(it.loadedMapCount)
                applyLauncherEffects(it)
                Gdx.graphics.requestRendering()
            }
        }
        animationTicker.start()
    }

    override fun pause() {
        animationTicker.stop()
    }

    override fun resume() {
        animationTicker.start()
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height)
    }

    override fun render(delta: Float) {
        clearScreen(0f, 0f, 0f, 1f)
        inputProcessor.handlePressedKeys()
        if (currentMap == null) return
        AnimationClock.beginFrame()
        camera.update()
        renderer.setView(camera)
        val renderStart = System.nanoTime()
        renderer.render()
        renderStats.record(spriteBatch.renderCalls, System.nanoTime() - renderStart)
        debugCapture.onFrameRendered(hasMap = true)
    }

    override fun hide() {
        prefsJob?.cancel()
        animationTicker.stop()
    }

    override fun dispose() {
        prefsJob?.cancel()
        animationTicker.dispose()
        renderer.dispose()
        spriteBatch.dispose()
    }

    private fun applyLauncherEffects(preferences: WallpaperPreferences) {
        camera.scrollStrength = if (preferences.useScroll) preferences.scrollStrength else 0f
        camera.launcherZoomStrength = if (preferences.useLauncherZoom) preferences.launcherZoomStrength else 0f
    }

    private fun setUnitsPerPixelByScale(scale: Scale) {
        val nextUnitsPerPixel = when (scale) {
            Scale.X1 -> 1f
            Scale.X2 -> 0.5f
            Scale.X3 -> 0.33f
            Scale.X4 -> 0.25f
            Scale.X5 -> 0.2f
        }

        if (viewport.unitsPerPixel != nextUnitsPerPixel) {
            viewport.unitsPerPixel = nextUnitsPerPixel
            viewport.update(Gdx.graphics.width, Gdx.graphics.height)
            randomizeVisibleMapPart(force = true)
        }
    }

    private fun setMapUpdateInterval(interval: MapUpdateInterval) {
        mapUpdateInterval = when (interval) {
            MapUpdateInterval.EVERY_SWITCH -> 1000f
            MapUpdateInterval.HOURS_2 -> 2f * 60f * 60f * 1000f
            MapUpdateInterval.HOURS_24 -> 24f * 60f * 60f * 1000f
            MapUpdateInterval.MINUTES_10 -> 10f * 60f * 1000f
            MapUpdateInterval.MINUTES_30 -> 30f * 60f * 1000f
        }
    }

    private fun shouldUpdateVisibleMapPart(force: Boolean): Boolean {
        val isInitialRender = lastMapUpdateTime == 0L

        val currentTime = System.currentTimeMillis()
        val timeSinceLastUpdate = currentTime - lastMapUpdateTime
        val updateInterval = max(mapUpdateInterval, GameConfig.MIN_MAP_UPDATE_INTERVAL_MS)
        val isTimeToUpdate = timeSinceLastUpdate >= updateInterval

        if (force || isInitialRender || isTimeToUpdate) {
            lastMapUpdateTime = currentTime
            return true
        }

        return false
    }

    fun randomizeVisibleMapPart(force: Boolean = false) {
        if (debugCapture.isEnabled) {
            showPinnedView()
            return
        }
        if (maps.isEmpty()) return
        val isNothingShown = currentMap == null
        if (!shouldUpdateVisibleMapPart(force || isNothingShown)) return

        mapSwitchCount++
        val switchNumber = mapSwitchCount
        // The oldest file is the next one to rotate out, regardless of which level is visible.
        val oldest = maps.values.first()
        val switchesPerMap = switchesBeforeMapChange(
            mapSize = oldest.first().mapSize,
            hasUnderground = oldest.any { it.isUnderground },
            tilesAcross = camera.viewportWidth / GameConfig.TILE_SIZE,
            tilesDown = camera.viewportHeight / GameConfig.TILE_SIZE,
        )
        if (mapSwitchCount >= switchesPerMap) {
            mapSwitchCount = 0
            onSwitchThresholdReached()
        }

        val rerollStart = System.currentTimeMillis()
        val nextMap = rollWellCoveredView()
        val showStart = System.currentTimeMillis()
        show(nextMap)
        log.info {
            "${Engine.TIMING_TAG} map switch #$switchNumber/$switchesPerMap (force=$force) " +
                "to '${nextMap.fileName}': reroll ${showStart - rerollStart}ms, show ${System.currentTimeMillis() - showStart}ms"
        }
    }

    /**
     * Rerolls level and camera position until objects cover enough of the view and, in dark mode, snow and sand
     * don't take too much of it; leaves the camera on the result.
     */
    private fun rollWellCoveredView(): GameMap {
        val isDarkMode = isDarkMode()
        val levels = maps.getValue(pickMapFile(maps.keys, currentMapName))
        val candidates = List(MAX_REROLLS) { levels.random() }
        for ((attempt, candidate) in candidates.withIndex()) {
            camera.randomizePosition(candidate.mapSize)
            val coverage = candidate.objectCoverage(
                camera.position.x, camera.position.y,
                camera.viewportWidth, camera.viewportHeight
            )
            val brightTerrainShare = candidate.terrainShare(
                camera.position.x, camera.position.y,
                camera.viewportWidth, camera.viewportHeight,
                BRIGHT_TERRAINS
            )
            log.debug {
                "Reroll ${attempt + 1}/$MAX_REROLLS: map='${candidate.fileName}' " +
                    "(underground=${candidate.isUnderground}) coverage=${"%.2f".format(coverage)} " +
                    "brightTerrain=${"%.2f".format(brightTerrainShare)} darkMode=$isDarkMode"
            }
            val isWellCovered = coverage >= MIN_OBJECT_COVERAGE
            val isTooBrightForDarkMode = isDarkMode && brightTerrainShare > MAX_BRIGHT_TERRAIN_SHARE_IN_DARK_MODE
            if (isWellCovered && !isTooBrightForDarkMode) return candidate
        }
        log.info { "No view out of $MAX_REROLLS attempts passed the checks; showing last view" }
        return candidates.last()
    }

    private fun showPinnedView() {
        val firstMap = maps.values.firstOrNull()?.firstOrNull() ?: return
        showFromRandomPosition(firstMap)
        val (x, y) = debugCapture.pinnedCamera ?: return
        camera.position.set(x, y, 0f)
        camera.update()
    }

    private fun showFromRandomPosition(map: GameMap) {
        camera.randomizePosition(map.mapSize)
        show(map)
    }

    private fun show(map: GameMap) {
        currentMap = map
        renderer.map = map.tiledMap
        Gdx.graphics.requestRendering()
    }

    companion object {
        private val log = logger<GameScreen>()
        private const val MIN_OBJECT_COVERAGE = 0.8f
        private const val MAX_REROLLS = 20
        private const val MAX_BRIGHT_TERRAIN_SHARE_IN_DARK_MODE = 0.2f
        private val BRIGHT_TERRAINS = setOf(TerrainDef.snowtl.id, TerrainDef.sandtl.id)
    }
}

/** Pick a file before choosing a level so underground maps get the same odds as surface-only maps. */
internal fun pickMapFile(files: Set<String>, current: String?, random: Random = Random.Default): String {
    if (files.size == 1) return files.first()
    return files.filterNot { it == current }.random(random)
}

private const val MIN_SWITCHES_PER_MAP = 10
private const val MAX_SWITCHES_PER_MAP = 30
private const val SCREENS_FOR_MAX_SWITCHES = 144
private const val UNDERGROUND_SCREEN_FACTOR = 1.5

/**
 * Views shown on one map before another map loads. Counts the screens that fit side by side on its surface, given
 * the [tilesAcross] by [tilesDown] tiles a screen shows at the current scale, adds half of them for an underground,
 * and maps the square root of that count from 1..[SCREENS_FOR_MAX_SWITCHES] onto 10..30, so the views grow with
 * the map's side length.
 */
internal fun switchesBeforeMapChange(mapSize: Int, hasUnderground: Boolean, tilesAcross: Float, tilesDown: Float): Int {
    val screensAcross = (mapSize / tilesAcross).toInt().coerceAtLeast(1)
    val screensDown = (mapSize / tilesDown).toInt().coerceAtLeast(1)
    val surfaceScreens = (screensAcross * screensDown).toDouble()
    val screens = if (hasUnderground) surfaceScreens * UNDERGROUND_SCREEN_FACTOR else surfaceScreens
    val progress = (sqrt(screens) - 1) / (sqrt(SCREENS_FOR_MAX_SWITCHES.toDouble()) - 1)
    val switches = MIN_SWITCHES_PER_MAP + progress * (MAX_SWITCHES_PER_MAP - MIN_SWITCHES_PER_MAP)
    return switches.roundToInt().coerceIn(MIN_SWITCHES_PER_MAP, MAX_SWITCHES_PER_MAP)
}
