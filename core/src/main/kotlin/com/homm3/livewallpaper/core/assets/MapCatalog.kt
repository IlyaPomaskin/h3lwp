package com.homm3.livewallpaper.core.assets

import com.homm3.livewallpaper.core.AssetPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The one store of what the app knows about the maps in [AssetPaths.USER_MAPS_FOLDER]: which are disabled, which
 * failed to parse and which had their DEFs collected. Kept in memory and in [AssetPaths.MAP_CATALOG_FILE], replaced
 * atomically on each change; records of maps no longer in the folder are dropped then. Get the shared instance with
 * [of], so the wallpaper, the settings screen and the installer see each other's changes. Blocking.
 */
class MapCatalog internal constructor(private val dataDir: File) {
    private val catalogFile = dataDir.resolve(AssetPaths.MAP_CATALOG_FILE)
    private val mapsFolder = dataDir.resolve(AssetPaths.USER_MAPS_FOLDER)
    private val writeLock = Any()
    private val state by lazy { MutableStateFlow(load()) }

    /** Every record by file name; the first access reads the file. */
    val records: StateFlow<Map<String, MapRecord>> get() = state

    fun disabledMaps(): Set<String> = state.value.disabledMapNames()

    fun setDisabled(fileNames: Collection<String>, isDisabled: Boolean) = update { records ->
        records + fileNames.associateWith { name -> (records[name] ?: MapRecord(name)).copy(isDisabled = isDisabled) }
    }

    /** The recorded validity of each of [mapFiles] still unchanged since; unchecked files are left out. */
    fun knownValidities(mapFiles: Collection<File>): Map<String, MapValidity> = mapFiles
        .mapNotNull { mapFile -> currentRecord(mapFile)?.validity?.let { mapFile.name to it } }
        .toMap()

    fun recordValidity(mapFile: File, validity: MapValidity) = recordValidities(mapOf(mapFile to validity))

    fun recordValidities(validities: Map<File, MapValidity>) {
        if (validities.isEmpty()) return
        update { records ->
            records + validities.map { (mapFile, validity) -> mapFile.name to records.forFile(mapFile).copy(validity = validity) }
        }
    }

    fun isDefsScanned(mapFile: File, hasHotaAssets: Boolean): Boolean =
        currentRecord(mapFile)?.defsScannedWithHota == hasHotaAssets

    /** Records the [validities] a DEF scan found; the valid maps count as scanned with [hasHotaAssets]. */
    fun recordDefScan(validities: Map<File, MapValidity>, hasHotaAssets: Boolean) {
        if (validities.isEmpty()) return
        update { records ->
            records + validities.map { (mapFile, validity) ->
                val record = records.forFile(mapFile).copy(validity = validity)
                mapFile.name to record.withDefScan(validity, hasHotaAssets)
            }
        }
    }

    private fun MapRecord.withDefScan(validity: MapValidity, hasHotaAssets: Boolean): MapRecord {
        val isScanned = validity == MapValidity.VALID
        if (isScanned) return copy(defsScannedWithHota = hasHotaAssets)
        return this
    }

    private fun currentRecord(mapFile: File): MapRecord? =
        state.value[mapFile.name]?.takeIf { it.stamp == MapStamp.of(mapFile) }

    private fun Map<String, MapRecord>.forFile(mapFile: File): MapRecord =
        (this[mapFile.name] ?: MapRecord(mapFile.name)).forStamp(MapStamp.of(mapFile))

    private fun update(transform: (Map<String, MapRecord>) -> Map<String, MapRecord>) = synchronized(writeLock) {
        val updated = transform(state.value).filterKeys { mapsFolder.resolve(it).isFile }
        catalogFile.writeTextAtomically(MapCatalogFormat.serialize(updated.values))
        state.value = updated
    }

    private fun load(): Map<String, MapRecord> {
        if (catalogFile.exists()) return MapCatalogFormat.parse(catalogFile.readText(Charsets.UTF_8))
        if (!LegacyMapFiles.exist(dataDir)) return emptyMap()

        val hasHotaAssets = dataDir.resolve(AssetPaths.HOTA_LOD_FILE).exists()
        val migrated = LegacyMapFiles.readRecords(dataDir, mapsFolder, hasHotaAssets)
        catalogFile.writeTextAtomically(MapCatalogFormat.serialize(migrated.values))
        LegacyMapFiles.delete(dataDir)
        return migrated
    }

    companion object {
        private val instances = ConcurrentHashMap<File, MapCatalog>()

        /** The process-wide catalog of [dataDir], the folder holding [AssetPaths.USER_MAPS_FOLDER]. */
        fun of(dataDir: File): MapCatalog = instances.computeIfAbsent(dataDir.absoluteFile.normalize(), ::MapCatalog)
    }
}
