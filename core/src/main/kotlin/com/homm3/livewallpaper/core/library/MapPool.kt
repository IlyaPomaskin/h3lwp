package com.homm3.livewallpaper.core.library

import kotlin.random.Random

/** One entry per file, oldest first. Loading may fail, so only evict after a replacement succeeds. */
internal class MapPool<T : Any>(
    private val random: Random,
    private val load: suspend (String) -> T?,
) {
    private val entries = linkedMapOf<String, T>()
    fun snapshot(): Map<String, T> = entries.toMap()
    val files: Set<String> get() = entries.keys

    fun clear() = entries.clear()

    fun retain(available: Set<String>) = entries.keys.retainAll(available)

    /** Keep the visible map when shrinking. When growing, try each missing file at most once. */
    suspend fun resize(count: Int, candidates: List<String>, currentFile: String?) {
        require(count > 0)
        while (entries.size > count) entries.remove(files.first { it != currentFile })
        if (entries.size == count) return
        for (file in (candidates.toSet() - files).shuffled(random)) {
            entries[file] = load(file) ?: continue
            if (entries.size == count) break
        }
    }

    suspend fun rotate(candidates: List<String>): Boolean {
        val order = if (entries.size <= 1) {
            randomLoadOrder(candidates, files.firstOrNull(), random)
        } else {
            candidates.filterNot { it in files }.shuffled(random)
        }
        return order.any { replaceWith(it) }
    }

    /** Manual navigation replaces the visible file when still pooled. Rotation evicts the oldest. */
    suspend fun replaceWith(file: String, currentFile: String? = null): Boolean {
        if (file in files) return true
        val loaded = load(file) ?: return false
        val victim = currentFile?.takeIf { it in files } ?: files.firstOrNull()
        if (victim != null) entries.remove(victim)
        entries[file] = loaded
        return true
    }
}
