package com.homm3.livewallpaper.core.assets

import kotlinx.coroutines.CancellationException
import java.io.File

/** What scanning maps found: the DEFs (lowercase names) they use and whether each map could be read. */
data class MapDefScan(val defNames: Set<String>, val validities: Map<File, MapValidity>)

/**
 * Reads the DEFs of each of [mapFiles] with [readDefs]; a map it throws for is [MapValidity.INVALID] and adds
 * nothing, so it isn't marked scanned. [CancellationException] is rethrown.
 */
fun scanMapDefs(mapFiles: List<File>, readDefs: (File) -> Set<String>): MapDefScan {
    val results = mapFiles.associateWith { mapFile -> runCatchingNonCancellation { readDefs(mapFile) } }
    return MapDefScan(
        defNames = results.values.flatMap { it.getOrNull().orEmpty() }.toSet(),
        validities = results.mapValues { (_, result) -> validityOf(result) },
    )
}

private fun validityOf(result: Result<Set<String>>): MapValidity {
    if (result.isSuccess) return MapValidity.VALID
    return MapValidity.INVALID
}

private inline fun <T> runCatchingNonCancellation(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
