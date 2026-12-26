package com.homm3.livewallpaper.core.assets

import kotlinx.coroutines.CancellationException
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MapDefScanTest {
    private val swamp = File("swamp.h3m")
    private val lake = File("lake.h3m")

    @Test
    fun `DEFs shared by several maps are listed once`() {
        val scan = scanMapDefs(listOf(swamp, lake)) { setOf("edg.def", "${it.name}.def") }

        assertEquals(setOf("edg.def", "swamp.h3m.def", "lake.h3m.def"), scan.defNames)
        assertEquals(mapOf(swamp to MapValidity.VALID, lake to MapValidity.VALID), scan.validities)
    }

    @Test
    fun `an unreadable map adds no DEFs and is invalid`() {
        val scan = scanMapDefs(listOf(swamp, lake)) { mapFile ->
            if (mapFile == lake) error("broken")
            setOf("swmptl.def")
        }

        assertEquals(setOf("swmptl.def"), scan.defNames)
        assertEquals(MapValidity.INVALID, scan.validities[lake])
    }

    @Test
    fun `cancellation is not taken for an unreadable map`() {
        assertFailsWith<CancellationException> {
            scanMapDefs(listOf(swamp)) { throw CancellationException("cancelled") }
        }
    }
}
