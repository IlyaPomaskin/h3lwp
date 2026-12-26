package com.homm3.livewallpaper.core.assets

import com.homm3.livewallpaper.parser.h3m.H3mReader
import java.io.File

enum class MapValidity { VALID, INVALID }

/** Size and modification time of a map file; another stamp means the file was replaced. */
data class MapStamp(val length: Long, val lastModified: Long) {
    companion object {
        fun of(mapFile: File) = MapStamp(mapFile.length(), mapFile.lastModified())
    }
}

/**
 * What the app knows about one map file. [isDisabled] is the user's choice and outlives file changes;
 * [validity] and [defsScannedWithHota] (the HotA availability its DEFs were collected with) hold for [stamp] only.
 */
data class MapRecord(
    val fileName: String,
    val isDisabled: Boolean = false,
    val stamp: MapStamp? = null,
    val validity: MapValidity? = null,
    val defsScannedWithHota: Boolean? = null,
) {
    /** This record for the file version with [currentStamp]: facts about another version are dropped. */
    fun forStamp(currentStamp: MapStamp): MapRecord {
        if (stamp == currentStamp) return this
        return copy(stamp = currentStamp, validity = null, defsScannedWithHota = null)
    }
}

fun Map<String, MapRecord>.disabledMapNames(): Set<String> =
    values.filter { it.isDisabled }.mapTo(mutableSetOf()) { it.fileName }

/** Fully parses [mapFile]. Blocking. */
fun parseMapValidity(mapFile: File): MapValidity = try {
    mapFile.inputStream().use { H3mReader.read(it) }
    MapValidity.VALID
} catch (e: Exception) {
    MapValidity.INVALID
}
