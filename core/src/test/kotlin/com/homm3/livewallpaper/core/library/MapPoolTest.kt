package com.homm3.livewallpaper.core.library

import com.homm3.livewallpaper.core.WallpaperPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MapPoolTest {
    private val loads = mutableListOf<String>()
    private val pool = MapPool(Random(42)) { file ->
        loads.add(file)
        file.takeUnless { it == "broken" }
    }
    private val files = listOf("a", "b", "c", "d")

    @Test
    fun `default loads one map and rotates to a different file`() = runBlocking {
        assertEquals(1, WallpaperPreferences().loadedMapCount)
        assertTrue(pool.rotate(files))
        val first = pool.files.single()
        assertTrue(pool.rotate(files))
        assertTrue(pool.files.single() != first)
    }

    @Test
    fun `resize reuses loaded maps and keeps the visible file when shrinking`() = runBlocking {
        pool.resize(2, files, null)
        val visible = pool.files.first()
        pool.resize(4, files, visible)
        assertEquals(files.toSet(), pool.files)
        pool.resize(1, files, visible)
        assertEquals(setOf(visible), pool.files)
        assertEquals(4, loads.size)
    }

    @Test
    fun `rotation replaces only the oldest and leaves the screen snapshot intact`() = runBlocking {
        pool.resize(3, files, null)
        val before = pool.snapshot()
        val order = before.keys.toList()
        val missing = files.single { it !in before }
        assertTrue(pool.rotate(files))
        assertEquals(order.drop(1) + missing, pool.files.toList())
        assertEquals(order, before.keys.toList())
        assertEquals(4, loads.size)
    }

    @Test
    fun `manual navigation replaces the visible map and preserves the oldest preload`() = runBlocking {
        pool.resize(3, files, null)
        val before = pool.files.toList()
        val current = before[1]
        val next = files.single { it !in before }

        assertTrue(pool.replaceWith(next, current))
        assertEquals((before - current) + next, pool.files.toList())
    }

    @Test
    fun `manual navigation keeps the pool intact on a cache hit or failed load`() = runBlocking {
        pool.resize(3, files, null)
        val before = pool.files.toList()
        assertTrue(pool.replaceWith(before.first(), before.last()))
        assertEquals(3, loads.size)
        assertFalse(pool.replaceWith("broken", before.last()))
        assertEquals(before, pool.files.toList())
    }

    @Test
    fun `manual navigation falls back to the oldest if rotation already evicted the visible map`() = runBlocking {
        pool.resize(3, files, null)
        val before = pool.files.toList()
        val next = files.single { it !in before }
        assertTrue(pool.replaceWith(next, "evicted"))
        assertEquals(before.drop(1) + next, pool.files.toList())
    }

    @Test
    fun `small libraries and failed loads do not displace valid maps`() = runBlocking {
        pool.resize(10, listOf("a", "a", "b", "broken"), null)
        assertEquals(setOf("a", "b"), pool.files)
        assertEquals(3, loads.size)
        assertFalse(pool.rotate(listOf("a", "b")))
        assertEquals(3, loads.size)
        assertFalse(pool.rotate(listOf("a", "b", "broken")))
        assertEquals(setOf("a", "b"), pool.files)
    }

    @Test
    fun `disabled maps are removed and their slots refilled without reloading survivors`() = runBlocking {
        pool.resize(2, listOf("a", "b"), null)
        pool.retain(setOf("b", "c"))
        pool.resize(2, listOf("b", "c"), "b")
        assertEquals(setOf("b", "c"), pool.files)
        assertEquals(3, loads.size)
        assertTrue(pool.replaceWith("b"))
        assertEquals(3, loads.size)
        pool.clear()
        assertTrue(pool.files.isEmpty())
    }
}
