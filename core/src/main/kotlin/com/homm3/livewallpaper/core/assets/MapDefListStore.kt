package com.homm3.livewallpaper.core.assets

import com.badlogic.gdx.Gdx
import com.homm3.livewallpaper.core.AssetPaths
import com.homm3.livewallpaper.parser.h3m.H3mReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ktx.log.logger
import java.io.File

/**
 * Every DEF (lowercase name) any scanned map has used, kept in [AssetPaths.MAP_DEFS_FILE]: each name once,
 * append-only, so DEFs of removed maps stay listed. Which map versions were scanned lives in [MapCatalog].
 * File work runs on [Dispatchers.IO]; call [update] from one coroutine at a time.
 */
class MapDefListStore(private val locator: GameDataLocator) {
    private var defNames: Set<String>? = null

    /** Scans the [fileNames] not scanned yet with [hasHotaAssets] and returns every listed DEF. */
    suspend fun update(fileNames: List<String>, hasHotaAssets: Boolean): Set<String> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val catalog = locator.mapCatalog()
        val current = defNames ?: readSaved()
        val mapFiles = fileNames.map { locator.mapFile(it).file() }
        val knownValidities = catalog.knownValidities(mapFiles)
        val filesToScan = mapFiles.filter { mapFile ->
            val isKnownInvalid = knownValidities[mapFile.name] == MapValidity.INVALID
            !isKnownInvalid && !catalog.isDefsScanned(mapFile, hasHotaAssets)
        }
        val collector = SpriteCollector(hasHotaAssets)
        val scan = scanMapDefs(filesToScan) { mapFile -> readDefs(mapFile, collector) }

        val newDefNames = scan.defNames - current
        appendDefNames(newDefNames)
        catalog.recordDefScan(scan.validities, hasHotaAssets)
        val updated = current + newDefNames
        defNames = updated
        log.info {
            "Map DEF list: ${updated.size} DEFs (+${newDefNames.size}), " +
                "scanned ${filesToScan.size} maps in ${System.currentTimeMillis() - start}ms"
        }
        updated
    }

    private fun readDefs(mapFile: File, collector: SpriteCollector): Set<String> = try {
        val map = mapFile.inputStream().use { H3mReader.read(it) }
        collector.collectNeededSprites(listOf(map))
    } catch (e: Exception) {
        log.error(e) { "Map DEF list: skipping '${mapFile.name}', failed to read" }
        throw e
    }

    private fun readSaved(): Set<String> {
        val file = Gdx.files.local(AssetPaths.MAP_DEFS_FILE)
        if (!file.exists()) return emptySet()
        return file.readString(CHARSET).lines().filter { it.isNotEmpty() }.toSet()
    }

    /** Called before the scan is recorded: a crash in between rescans maps instead of losing DEFs. */
    private fun appendDefNames(newDefNames: Set<String>) {
        if (newDefNames.isEmpty()) return
        val text = newDefNames.sorted().joinToString(separator = LINE_SEPARATOR, postfix = LINE_SEPARATOR)
        Gdx.files.local(AssetPaths.MAP_DEFS_FILE).writeString(text, true, CHARSET)
    }

    companion object {
        private val log = logger<MapDefListStore>()
        private val CHARSET = Charsets.UTF_8.name()
        private const val LINE_SEPARATOR = "\n"
    }
}
