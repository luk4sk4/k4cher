package com.supernova.launcher.k4cher.campo

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.k4cher.GateActivity

// k4cher CAMPO: the apps pinned to the home, in order, as app keys
// ("package/class/userSerial", the gate's own). Pure, so it is tested off
// the device.
object CampoPins {

    const val MAX = 10

    fun encode(keys: List<String>): String = keys.joinToString(SEPARATOR)

    // Null when never set: the home then starts from Supernova's own.
    fun decode(raw: String?): List<String>? = raw?.split(SEPARATOR)?.filter { it.isNotBlank() }

    // The first pins: the apps on Supernova's first page, row by row, then
    // its dock, as many as fit.
    fun defaults(items: List<LauncherItem>): List<String> {
        val apps = items.filter { it.itemType == ItemType.APP && it.packageName != null && it.className != null }
        val page = apps.filter { it.container == ContainerType.WORKSPACE && it.page == 0 }
            .sortedWith(compareBy({ it.cellY }, { it.cellX }))
        val dock = apps.filter { it.container == ContainerType.DOCK }.sortedBy { it.rank }
        return (page + dock)
            .map { GateActivity.key(it.packageName.orEmpty(), it.className.orEmpty(), it.userSerial) }
            .distinct()
            .take(MAX)
    }

    // Null when the home is full.
    fun pin(keys: List<String>, key: String): List<String>? = when {
        key in keys -> keys
        keys.size >= MAX -> null
        else -> keys + key
    }

    fun unpin(keys: List<String>, key: String): List<String> = keys - key

    private const val SEPARATOR = "\n"
}
