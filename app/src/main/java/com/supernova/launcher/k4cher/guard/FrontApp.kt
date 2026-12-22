package com.supernova.launcher.k4cher.guard

import android.app.Activity
import android.app.Application
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Bundle
import com.supernova.launcher.k4cher.UsageReader
import com.supernova.launcher.k4cher.UsageTime
import java.lang.ref.WeakReference

// k4cher: whether the app the guard believes in front really still is.
// Window-state events alone can't say: they come batched (the last of a
// burst wins), and an app being left can fire one after home's (its
// closing window, a picture-in-picture one), so the guard would go on
// counting its time, and keep the screen grey, over home. Asked at every
// check: is one of k4cher's own screens in use, or did the app's own
// screen pause and not come back?
object FrontApp {

    private const val LOOK_BACK_MS = 12_000L
    private const val GRACE_MS = 1_000L

    // k4cher's screen that is resumed, home included; read by its focus, so
    // an app in a floating window over home still counts as in front.
    private var own: WeakReference<Activity>? = null

    fun install(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                own = WeakReference(activity)
            }

            override fun onActivityPaused(activity: Activity) {
                if (own?.get() === activity) own = null
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    fun left(context: Context, packageName: String): Boolean =
        own?.get()?.hasWindowFocus() == true || pausedByUse(context, packageName)

    // For another app or launcher in front. Needs usage access; without it
    // the events are all there is.
    private fun pausedByUse(context: Context, packageName: String): Boolean {
        val now = System.currentTimeMillis()
        val events = context.getSystemService(UsageStatsManager::class.java)
            ?.takeIf { UsageReader.hasAccess(context) }
            ?.queryEvents(now - LOOK_BACK_MS, now) ?: return false
        val event = UsageEvents.Event()
        val found = mutableListOf<UsageTime.Event>()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.packageName == packageName) {
                found += UsageTime.Event(event.eventType, event.timeStamp, event.className.orEmpty())
            }
        }
        return paused(found, now, GRACE_MS)
    }

    // Paused last, and for longer than one of its screens takes to give way
    // to the next.
    fun paused(events: List<UsageTime.Event>, nowMs: Long, graceMs: Long): Boolean {
        val last = events.lastOrNull { it.type == UsageTime.RESUMED || it.type == UsageTime.PAUSED }
        return last?.type == UsageTime.PAUSED && nowMs - last.timeMillis >= graceMs
    }
}
