package com.supernova.launcher.k4cher.campo

import android.content.Context
import android.content.pm.ShortcutInfo
import android.os.UserManager
import com.supernova.launcher.R
import com.supernova.launcher.appGraph
import com.supernova.launcher.k4cher.Gate
import kotlinx.coroutines.flow.first

// k4cher CAMPO: a shortcut an app asked to add ("add to home screen"), once
// Supernova has put it on its workspace. CAMPO covers that, so it is pinned
// to CAMPO's home too.
object CampoPinRequest {

    // Where it went, to tell the user. Null while CAMPO is off, when the
    // workspace is in sight and Supernova's own message is the right one.
    suspend fun pin(context: Context, shortcut: ShortcutInfo): String? {
        val store = CampoStore.get(context)
        if (!store.enabled()) return null
        val items = context.appGraph.repository.modelFlow.first().items
        val users = context.getSystemService(UserManager::class.java)
        val serial = users?.getSerialNumberForUser(shortcut.userHandle) ?: 0L
        return CampoShortcuts.find(items, shortcut.`package`, shortcut.id, serial)?.let { app ->
            val pinned = store.updatePins(CampoPins.defaults(items)) { CampoPins.pin(it, Gate.keyOf(app)) }
            context.getString(if (pinned) R.string.k4cher_shortcut_added else R.string.k4cher_shortcut_in_drawer)
        }
    }
}
