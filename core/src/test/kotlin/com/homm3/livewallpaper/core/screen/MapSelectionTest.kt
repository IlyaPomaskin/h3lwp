package com.homm3.livewallpaper.core.screen

import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals

class MapSelectionTest {
    @Test
    fun `a single map keeps showing new views of the same file`() {
        assertEquals("a", pickMapFile(setOf("a"), "a"))
    }

    @Test
    fun `every other file is eligible but the current one never repeats`() {
        val files = setOf("a", "b", "c")
        val random = Random(42)
        for (current in listOf("a", "b", "c", "removed", null)) {
            val picks = List(100) { pickMapFile(files, current, random) }
            assertEquals(files.filterNot { it == current }.toSet(), picks.toSet())
        }
    }
}
