package com.homm3.livewallpaper.core.assets

import java.io.File

/**
 * The files [MapCatalog] replaced: `disabled-maps.txt` (one name per line), and `map-validity.txt` and
 * `sprite-defs-scanned-maps.txt` (append-only `name, length, lastModified, value` lines; the latest line wins).
 */
internal object LegacyMapFiles {
    private const val DISABLED_MAPS_FILE = "disabled-maps.txt"
    private const val VALIDITY_FILE = "map-validity.txt"
    private const val SCANNED_MAPS_FILE = "sprite-defs-scanned-maps.txt"
    private val ALL_FILES = listOf(DISABLED_MAPS_FILE, VALIDITY_FILE, SCANNED_MAPS_FILE)
    private const val FIELD_SEPARATOR = "\t"
    private const val STAMPED_FIELD_COUNT = 4

    private data class StampedValue(val fileName: String, val stamp: MapStamp, val value: String)

    fun exist(dataDir: File): Boolean = ALL_FILES.any { dataDir.resolve(it).exists() }

    /** Records of the maps in [mapsFolder] the legacy files mention, keeping only facts about the current file versions. */
    fun readRecords(dataDir: File, mapsFolder: File, hasHotaAssets: Boolean): Map<String, MapRecord> {
        val disabledMaps = readLines(dataDir.resolve(DISABLED_MAPS_FILE)).toSet()
        val validities = readStampedValues(dataDir.resolve(VALIDITY_FILE))
        val scans = readStampedValues(dataDir.resolve(SCANNED_MAPS_FILE))
        val fileNames = disabledMaps + validities.map { it.fileName } + scans.map { it.fileName }

        return fileNames
            .map { mapsFolder.resolve(it) }
            .filter { it.isFile }
            .map { mapFile ->
                val stamp = MapStamp.of(mapFile)
                val matchesFile = { value: StampedValue -> value.fileName == mapFile.name && value.stamp == stamp }
                val validity = validities.lastOrNull(matchesFile)?.let { value -> MapValidity.entries.find { it.name == value.value } }
                val scannedWithHota = scans.filter(matchesFile).mapNotNull { it.value.toBooleanStrictOrNull() }
                MapRecord(
                    fileName = mapFile.name,
                    isDisabled = mapFile.name in disabledMaps,
                    stamp = stamp,
                    validity = validity,
                    defsScannedWithHota = scannedWithHota.firstOrNull { it == hasHotaAssets } ?: scannedWithHota.lastOrNull(),
                )
            }
            .associateBy { it.fileName }
    }

    fun delete(dataDir: File) {
        ALL_FILES.forEach { dataDir.resolve(it).delete() }
    }

    private fun readLines(file: File): List<String> {
        if (!file.exists()) return emptyList()
        return file.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
    }

    private fun readStampedValues(file: File): List<StampedValue> = readLines(file).mapNotNull { line ->
        val fields = line.split(FIELD_SEPARATOR)
        if (fields.size != STAMPED_FIELD_COUNT) return@mapNotNull null
        val (fileName, length, lastModified, value) = fields
        val stamp = MapStamp(length.toLongOrNull() ?: return@mapNotNull null, lastModified.toLongOrNull() ?: return@mapNotNull null)
        StampedValue(fileName, stamp, value)
    }
}
