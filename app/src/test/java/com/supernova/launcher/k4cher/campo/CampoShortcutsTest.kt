package com.supernova.launcher.k4cher.campo

import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class CampoShortcutsTest {

    private fun web(id: String, shortcut: String = "lovves") = LauncherItem(
        id = id, itemType = ItemType.SHORTCUT, label = "Lovves",
        packageName = "com.brave.browser", shortcutId = shortcut
    )

    private val app = LauncherItem(id = "a", itemType = ItemType.APP, packageName = "p", className = "p.Main")

    @Test
    fun `lists shortcuts, not apps, folders or broken ones`() {
        val folder = LauncherItem(id = "f", itemType = ItemType.FOLDER)
        val items = listOf(app, web("1"), folder, web("2").copy(shortcutId = null))
        assertEquals(listOf("Lovves"), CampoShortcuts.apps(items).map { it.label })
    }

    @Test
    fun `one added twice shows once and goes at once`() {
        val items = listOf(web("1"), web("2"), web("3", shortcut = "other"))
        val listed = CampoShortcuts.apps(items)
        assertEquals(2, listed.size)
        assertEquals(listOf("1", "2"), CampoShortcuts.copiesOf(listed.first(), items).map { it.id })
    }

    @Test
    fun `finds its item back, and never one for a real app`() {
        val items = listOf(web("1"), app)
        assertEquals("1", CampoShortcuts.itemOf(CampoShortcuts.apps(items).single(), items)?.id)
        val real = LaunchableApp("p", "p.Main", "P")
        assertFalse(CampoShortcuts.isShortcut(real))
        assertNull(CampoShortcuts.itemOf(real, items))
    }

    @Test
    fun `finds the one an app just asked for`() {
        val items = listOf(web("1", shortcut = "other"), web("2"))
        val found = CampoShortcuts.find(items, "com.brave.browser", "lovves", 0L)
        assertEquals("2", CampoShortcuts.itemOf(found!!, items)?.id)
        assertNull(CampoShortcuts.find(items, "com.android.chrome", "lovves", 0L))
    }
}
