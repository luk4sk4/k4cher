package com.supernova.launcher.k4cher.guard

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

// k4cher: which screen of an app is in front, from window-state events.
// An event names an activity when one starts, but only a view class
// ("android.widget.FrameLayout") when a task comes back from recents or a
// dialog opens over it; then the app's last activity is still the one in
// front. What is an activity is asked of the package manager once per
// name, as Defang does.
class ScreenNames(private val context: Context) {

    private val known = mutableMapOf<String, Boolean>()
    private val last = mutableMapOf<String, String>()

    fun current(packageName: String, className: String?): String? {
        if (className != null && isActivity(packageName, className)) last[packageName] = className
        return last[packageName]
    }

    private fun isActivity(packageName: String, className: String): Boolean = known.getOrPut(className) {
        runCatching {
            context.packageManager.getActivityInfo(ComponentName(packageName, className), PackageManager.MATCH_ALL)
        }.isSuccess
    }
}
