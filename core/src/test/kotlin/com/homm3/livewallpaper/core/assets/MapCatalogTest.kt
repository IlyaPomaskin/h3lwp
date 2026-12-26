package com.homm3.livewallpaper.core.assets

import com.homm3.livewallpaper.core.AssetPaths
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class MapCatalogTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val dataDir: File get() = tempFolder.root
    private val catalogFile: File get() = dataDir.resolve(AssetPaths.MAP_CATALOG_FILE)

    private fun newCatalog() = MapCatalog(dataDir)

    private fun mapFile(name: String, content: ByteArray = byteArrayOf(1, 2, 3)): File =
        dataDir.resolve(AssetPaths.USER_MAPS_FOLDER).resolve(name).apply {
            parentFile.mkdirs()
            writeBytes(content)
        }

    @Test
    fun `an empty folder has no records and writes no file`() {
        assertEquals(emptyMap(), newCatalog().records.value)
        assertFalse(catalogFile.exists())
    }

    @Test
    fun `changes survive a reload`() {
        val valid = mapFile("valid.h3m")
        val disabled = mapFile("disabled.h3m")
        newCatalog().apply {
            recordValidity(valid, MapValidity.VALID)
            setDisabled(listOf(disabled.name), isDisabled = true)
        }

        val reloaded = newCatalog()

        assertEquals(setOf("disabled.h3m"), reloaded.disabledMaps())
        assertEquals(mapOf("valid.h3m" to MapValidity.VALID), reloaded.knownValidities(listOf(valid, disabled)))
    }

    @Test
    fun `writes a header and one sorted line per map`() {
        val first = mapFile("a.h3m")
        val second = mapFile("b.h3m")
        val catalog = newCatalog()
        catalog.setDisabled(listOf(second.name), isDisabled = true)
        catalog.recordDefScan(mapOf(first to MapValidity.VALID), hasHotaAssets = true)

        val lines = catalogFile.readLines()

        assertEquals("#maps v1", lines.first())
        assertEquals("a.h3m\tfalse\t3\t${first.lastModified()}\tVALID\ttrue", lines[1])
        assertEquals("b.h3m\ttrue\t-\t-\t-\t-", lines[2])
    }

    @Test
    fun `a replaced file loses its validity and scan but stays disabled`() {
        val map = mapFile("a.h3m")
        val catalog = newCatalog()
        catalog.setDisabled(listOf(map.name), isDisabled = true)
        catalog.recordDefScan(mapOf(map to MapValidity.VALID), hasHotaAssets = false)

        map.writeBytes(byteArrayOf(1, 2, 3, 4))

        assertEquals(emptyMap(), catalog.knownValidities(listOf(map)))
        assertFalse(catalog.isDefsScanned(map, hasHotaAssets = false))
        assertEquals(setOf("a.h3m"), catalog.disabledMaps())
    }

    @Test
    fun `a DEF scan counts only for the HotA availability it ran with`() {
        val map = mapFile("a.h3m")
        val catalog = newCatalog()

        catalog.recordDefScan(mapOf(map to MapValidity.VALID), hasHotaAssets = false)

        assertTrue(catalog.isDefsScanned(map, hasHotaAssets = false))
        assertFalse(catalog.isDefsScanned(map, hasHotaAssets = true))
    }

    @Test
    fun `an invalid map is not marked scanned`() {
        val map = mapFile("a.h3m")
        val catalog = newCatalog()

        catalog.recordDefScan(mapOf(map to MapValidity.INVALID), hasHotaAssets = true)

        assertFalse(catalog.isDefsScanned(map, hasHotaAssets = true))
        assertEquals(mapOf("a.h3m" to MapValidity.INVALID), catalog.knownValidities(listOf(map)))
    }

    @Test
    fun `records of maps no longer in the folder are dropped on the next change`() {
        val removed = mapFile("removed.h3m")
        val kept = mapFile("kept.h3m")
        val catalog = newCatalog()
        catalog.setDisabled(listOf(removed.name, kept.name), isDisabled = true)

        removed.delete()
        catalog.setDisabled(listOf(kept.name), isDisabled = false)

        assertEquals(setOf("kept.h3m"), catalog.records.value.keys)
    }

    @Test
    fun `migrates the legacy files and deletes them`() {
        val map = mapFile("a.h3m")
        val stale = mapFile("b.h3m")
        val stamp = "${map.length()}\t${map.lastModified()}"
        dataDir.resolve("disabled-maps.txt").writeText("a.h3m\ngone.h3m")
        dataDir.resolve("map-validity.txt").writeText("a.h3m\t$stamp\tINVALID\na.h3m\t$stamp\tVALID\nb.h3m\t1\t1\tVALID\n")
        dataDir.resolve("sprite-defs-scanned-maps.txt").writeText("a.h3m\t$stamp\tfalse\nb.h3m\t1\t1\tfalse\n")

        val catalog = newCatalog()

        assertEquals(setOf("a.h3m"), catalog.disabledMaps())
        assertEquals(mapOf("a.h3m" to MapValidity.VALID), catalog.knownValidities(listOf(map, stale)))
        assertTrue(catalog.isDefsScanned(map, hasHotaAssets = false))
        assertFalse(catalog.isDefsScanned(stale, hasHotaAssets = false))
        assertTrue(catalogFile.exists())
        assertEquals(listOf(AssetPaths.MAP_CATALOG_FILE, AssetPaths.USER_MAPS_FOLDER), dataDir.list().orEmpty().sorted())
    }

    @Test
    fun `unparsable lines are skipped`() {
        val map = mapFile("a.h3m")
        catalogFile.writeText("#maps v1\ngarbage\na.h3m\ttrue\t-\t-\t-\t-\n")

        assertEquals(setOf(map.name), newCatalog().disabledMaps())
    }

    @Test
    fun `the shared instance is the same for the same folder`() {
        assertSame(MapCatalog.of(dataDir), MapCatalog.of(dataDir.resolve("x/..")))
    }

    @Test
    fun `concurrent updates lose nothing`() {
        val names = (1..THREAD_COUNT).map { mapFile("map$it.h3m").name }
        val catalog = newCatalog()

        names.map { name -> thread { catalog.setDisabled(listOf(name), isDisabled = true) } }.forEach { it.join() }

        assertEquals(names.toSet(), newCatalog().disabledMaps())
    }

    @Test
    fun `parses a garbage map as invalid`() {
        assertEquals(MapValidity.INVALID, parseMapValidity(mapFile("garbage.h3m", ByteArray(GARBAGE_SIZE) { 0x7F })))
    }

    private companion object {
        const val THREAD_COUNT = 16
        const val GARBAGE_SIZE = 64
    }
}
