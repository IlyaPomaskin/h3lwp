package com.homm3.livewallpaper.core.assets

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DisabledMapsStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val storeFile: File get() = tempFolder.root.resolve("disabled-maps.txt")
    private val store: DisabledMapsStore get() = DisabledMapsStore(storeFile)

    @Test
    fun `a missing file means no disabled maps`() {
        assertEquals(emptySet(), store.read())
    }

    @Test
    fun `reads one map per line and skips blank lines`() {
        storeFile.writeText("a.h3m\n\nb.h3m\n  \n")

        assertEquals(setOf("a.h3m", "b.h3m"), store.read())
    }

    @Test
    fun `update writes the same newline separated format`() {
        store.update { it + listOf("a.h3m", "b.h3m") }

        assertEquals("a.h3m\nb.h3m", storeFile.readText())
    }

    @Test
    fun `update transforms the current maps and returns the result`() {
        storeFile.writeText("a.h3m\nb.h3m")

        val result = store.update { it - "a.h3m" + "c.h3m" }

        assertEquals(setOf("b.h3m", "c.h3m"), result)
        assertEquals(result, store.read())
    }

    @Test
    fun `update leaves no temp file behind`() {
        store.update { it + "a.h3m" }
        store.update { it + "b.h3m" }

        assertEquals(listOf(storeFile.name), tempFolder.root.list().orEmpty().toList())
    }

    @Test
    fun `update creates missing parent folders`() {
        val nestedStore = DisabledMapsStore(tempFolder.root.resolve("nested/disabled-maps.txt"))

        nestedStore.update { it + "a.h3m" }

        assertEquals(setOf("a.h3m"), nestedStore.read())
    }

    @Test
    fun `concurrent updates from separate instances lose nothing`() {
        val mapNames = (1..THREAD_COUNT).map { "map$it.h3m" }

        mapNames.map { name -> thread { DisabledMapsStore(storeFile).update { it + name } } }.forEach { it.join() }

        assertEquals(mapNames.toSet(), store.read())
        assertFalse(tempFolder.root.resolve("disabled-maps.txt.tmp").exists())
    }

    private companion object {
        const val THREAD_COUNT = 16
    }
}
