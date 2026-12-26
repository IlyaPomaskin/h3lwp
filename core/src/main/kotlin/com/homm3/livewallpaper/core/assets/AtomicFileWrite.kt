package com.homm3.livewallpaper.core.assets

import java.io.File
import java.io.IOException

private const val TEMP_SUFFIX = ".tmp"

/** Replaces the file with [text] via a synced temp file and a rename, so a reader never sees a half-written file. */
internal fun File.writeTextAtomically(text: String) {
    parentFile?.mkdirs()
    val tempFile = resolveSibling(name + TEMP_SUFFIX)
    tempFile.outputStream().use { output ->
        output.write(text.toByteArray(Charsets.UTF_8))
        output.fd.sync()
    }
    if (tempFile.renameTo(this)) return

    // Windows can't rename over an existing file; the brief gap only matters on the desktop build.
    delete()
    if (tempFile.renameTo(this)) return
    tempFile.delete()
    throw IOException("Failed to replace $absolutePath")
}
