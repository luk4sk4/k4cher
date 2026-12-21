package com.supernova.launcher.k4cher.guard

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.supernova.launcher.R

// k4cher: "Foco" in k4cher's own app menu (a long press on its entry), the
// quick way to ajustes · foco. Dynamic rather than in the manifest: a
// manifest shortcut names its package outright, and the debug build's is
// another.
object FocusShortcut {

    fun publish(context: Context) {
        val shortcut = ShortcutInfoCompat.Builder(context, ID)
            .setShortLabel(context.getString(R.string.k4cher_focus_shortcut))
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_k4cher_focus))
            .setIntent(Intent(context, FocusActivity::class.java).setAction(Intent.ACTION_VIEW))
            .build()
        runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, shortcut) }
    }

    private const val ID = "k4cher_focus"
}
