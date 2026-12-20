package com.supernova.launcher.k4cher.campo

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CampoPinsTest {

    private fun app(pkg: String, x: Int = 0, y: Int = 0, page: Int = 0) =
        LauncherItem(id = pkg, itemType = ItemType.APP, page = page, cellX = x, cellY = y,
            packageName = pkg, className = "$pkg.Main")

    private fun dock(pkg: String, rank: Int) = app(pkg).copy(container = ContainerType.DOCK, rank = rank)

    @Test
    fun `defaults take the first page row by row, then the dock`() {
        val items = listOf(
            app("b", x = 1, y = 0), app("c", y = 1), app("a", x = 0, y = 0),
            app("far", page = 1),
            dock("dock2", rank = 2), dock("dock1", rank = 1),
            LauncherItem(id = "w", itemType = ItemType.WIDGET)
        )
        assertEquals(
            listOf("a/a.Main/0", "b/b.Main/0", "c/c.Main/0", "dock1/dock1.Main/0", "dock2/dock2.Main/0"),
            CampoPins.defaults(items)
        )
    }

    @Test
    fun `defaults stop at ten and drop repeats`() {
        val items = (0 until 12).map { app("p$it", x = it) } + dock("p0", rank = 0)
        val pins = CampoPins.defaults(items)
        assertEquals(CampoPins.MAX, pins.size)
        assertEquals(pins.distinct(), pins)
    }

    @Test
    fun `pin adds at the end until full`() {
        val nine = (0 until 9).map { "k$it" }
        val ten = CampoPins.pin(nine, "new")
        assertEquals("new", ten?.last())
        assertNull(CampoPins.pin(ten.orEmpty(), "more"))
        // Pinning one already there changes nothing, even when full.
        assertEquals(ten, CampoPins.pin(ten.orEmpty(), "k0"))
        assertEquals(nine, CampoPins.unpin(ten.orEmpty(), "new"))
    }

    @Test
    fun `round trips and tells never set from empty`() {
        val keys = listOf("a/b/0", "c/d/10")
        assertEquals(keys, CampoPins.decode(CampoPins.encode(keys)))
        assertEquals(emptyList<String>(), CampoPins.decode(CampoPins.encode(emptyList())))
        assertNull(CampoPins.decode(null))
    }
}
