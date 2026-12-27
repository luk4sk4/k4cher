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
    private const val START_LOOK_BACK_MS = 3_600_000L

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
        val found = lately(context, now)?.filter { it.first == packageName } ?: return false
        return paused(found.map { it.second }, now, GRACE_MS)
    }

    // Which app is in front when a window of [packageName] that is none of
    // its screens says it is: a panel floating over another app (a phone
    // maker's game or side bar) says so too, and must not pass its level on
    // to the app under it. [known] is the app in front before; null is none
    // of the user's. Without usage access the window is believed.
    fun behind(context: Context, packageName: String, known: String?): String? {
        val events = lately(context, System.currentTimeMillis()) ?: return packageName
        return resumed(events, packageName) ?: if (own?.get() != null) null else known ?: packageName
    }

    // The app in front as the guard starts, with no event yet to name it: a
    // service restarted by the phone with an app open would otherwise not
    // see it, nor its session's end, until another window opened.
    fun atStart(context: Context): String? =
        lately(context, System.currentTimeMillis(), START_LOOK_BACK_MS)?.let { resumed(it, "") }

    // [packageName] if one of its screens is on, else the last app that put
    // one on; null when none did lately. A permission dialog is over the app
    // that asks, not in its place.
    fun resumed(events: List<Pair<String, UsageTime.Event>>, packageName: String): String? {
        val on = events.filter { it.first !in Foreground.TRANSIENT }
            .filter { it.second.type == UsageTime.RESUMED || it.second.type == UsageTime.PAUSED }
            .associateBy { it.first to it.second.activity }.values
            .filter { it.second.type == UsageTime.RESUMED }
        return if (on.any { it.first == packageName }) packageName else on.maxByOrNull { it.second.timeMillis }?.first
    }

    // Every app's screens of the last seconds, oldest first; null without
    // usage access.
    private fun lately(
        context: Context,
        now: Long,
        lookBackMs: Long = LOOK_BACK_MS
    ): List<Pair<String, UsageTime.Event>>? {
        val events = context.getSystemService(UsageStatsManager::class.java)
            ?.takeIf { UsageReader.hasAccess(context) }
            ?.queryEvents(now - lookBackMs, now) ?: return null
        val event = UsageEvents.Event()
        val found = mutableListOf<Pair<String, UsageTime.Event>>()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            found += event.packageName to
                UsageTime.Event(event.eventType, event.timeStamp, event.className.orEmpty())
        }
        return found
    }

    // None of its screens on, and the last one paused for longer than it
    // takes to give way to the next. Screen by screen: moving inside an app,
    // the next one may resume before the one under it pauses.
    fun paused(events: List<UsageTime.Event>, nowMs: Long, graceMs: Long): Boolean {
        val last = events.filter { it.type == UsageTime.RESUMED || it.type == UsageTime.PAUSED }
            .associateBy { it.activity }.values
        return last.isNotEmpty() && last.all { it.type == UsageTime.PAUSED && nowMs - it.timeMillis >= graceMs }
    }
}
