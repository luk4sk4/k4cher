package com.supernova.launcher.k4cher.campo

import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.gesture.ActionShortcut

// k4cher CAMPO: the shortcuts other apps asked to put on the home (a web
// page added from a browser, a contact). Supernova keeps them on its
// workspace, which CAMPO covers, so they were accepted and never seen. Here
// they stand in CAMPO's lists as one more app, told apart by a class name
// no real app can have. Pure, so it is tested off the device.
object CampoShortcuts {

    private const val PREFIX = "k4cher:shortcut:"

    fun isShortcut(app: LaunchableApp): Boolean = app.className.startsWith(PREFIX)

    // One per shortcut: added twice, it is still one thing to open.
    fun apps(items: List<LauncherItem>): List<LaunchableApp> =
        items.filter(::isListed).distinctBy(::identity).map(::asApp)

    fun asApp(item: LauncherItem) = LaunchableApp(
        packageName = item.packageName.orEmpty(),
        className = PREFIX + item.id,
        label = item.label,
        userSerial = item.userSerial
    )

    fun itemOf(app: LaunchableApp, items: List<LauncherItem>): LauncherItem? {
        if (!isShortcut(app)) return null
        val id = app.className.removePrefix(PREFIX)
        return items.firstOrNull { it.id == id }
    }

    // The item and its repeats: what removing it takes away.
    fun copiesOf(app: LaunchableApp, items: List<LauncherItem>): List<LauncherItem> {
        val item = itemOf(app, items) ?: return emptyList()
        return items.filter { isListed(it) && identity(it) == identity(item) }
    }

    // As listed, the one just asked for by an app.
    fun find(items: List<LauncherItem>, packageName: String, shortcutId: String, userSerial: Long): LaunchableApp? =
        apps(items.filter {
            it.packageName == packageName && it.shortcutId == shortcutId && it.userSerial == userSerial
        }).firstOrNull()

    // Not the launcher's own actions: CAMPO has its own ways to those.
    private fun isListed(item: LauncherItem): Boolean {
        val opens = item.intentUri?.let { ActionShortcut.decode(it) == null }
            ?: (item.packageName != null && item.shortcutId != null)
        return item.itemType == ItemType.SHORTCUT && opens
    }

    private fun identity(item: LauncherItem): Any =
        item.intentUri ?: Triple(item.packageName, item.shortcutId, item.userSerial)
}
