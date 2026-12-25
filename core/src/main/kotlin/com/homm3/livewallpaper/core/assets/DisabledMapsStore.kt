package com.homm3.livewallpaper.core.assets

import java.io.File
import java.io.IOException

/**
 * The map file names the user took out of rotation, one per line, shared by the wallpaper, the settings screen and
 * the installer. Writes replace the file atomically, so a reader never sees a half-written list.
 */
class DisabledMapsStore(private val storeFile: File) {

    fun read(): Set<String> = synchronized(fileLock) { readUnlocked() }

    /** Replaces the disabled maps with [transform] of the current ones in one step and returns the result. */
    fun update(transform: (Set<String>) -> Set<String>): Set<String> = synchronized(fileLock) {
        val disabledMaps = transform(readUnlocked())
        writeAtomically(disabledMaps.joinToString(LINE_SEPARATOR))
        disabledMaps
    }

    private fun readUnlocked(): Set<String> {
        if (!storeFile.exists()) return emptySet()
        return storeFile.readLines(Charsets.UTF_8).filter { it.isNotBlank() }.toSet()
    }

    private fun writeAtomically(content: String) {
        storeFile.parentFile?.mkdirs()
        val tempFile = storeFile.resolveSibling(storeFile.name + TEMP_SUFFIX)
        tempFile.outputStream().use { output ->
            output.write(content.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        if (tempFile.renameTo(storeFile)) return

        // Windows can't rename over an existing file; the brief gap only matters on the desktop build.
        storeFile.delete()
        if (tempFile.renameTo(storeFile)) return
        tempFile.delete()
        throw IOException("Failed to replace ${storeFile.absolutePath}")
    }

    private companion object {
        const val LINE_SEPARATOR = "\n"
        const val TEMP_SUFFIX = ".tmp"
        val fileLock = Any()
    }
}
