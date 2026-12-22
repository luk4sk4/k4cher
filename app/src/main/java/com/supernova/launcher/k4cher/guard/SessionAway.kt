package com.supernova.launcher.k4cher.guard

import android.accessibilityservice.AccessibilityService
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.os.Handler
import android.os.Looper
import com.supernova.launcher.k4cher.UsageReader
import com.supernova.launcher.k4cher.UsageTime
import com.supernova.launcher.runLogged

// k4cher: an app left before its time is up may still be on screen: in a
// picture-in-picture window, or in the other half of a split one. When its
// session ends and it is, the time ends there too: a window beside is
// closed as in front, and what a floating one plays is paused, again if it
// is played again, for as long as its rest. An app really gone (its music
// in the background included) is left alone. Needs usage access.
class SessionAway(private val service: AccessibilityService) {

    enum class Seen { GONE, FLOATING, BESIDE }

    private val store = GuardStore.get(service)
    private val handler = Handler(Looper.getMainLooper())
    private val watched = mutableMapOf<String, Runnable>()

    // [packageName] was just left; nothing to do unless its session runs.
    fun watch(packageName: String) {
        val now = System.currentTimeMillis()
        if (!GuardPolicy.inSession(store.current(), packageName, now)) return
        back(packageName)
        val since = now - LOOK_BACK_MS
        lateinit var look: Runnable
        look = Runnable {
            var again = false
            runLogged("watch an app left") { again = look(packageName, since) }
            if (again) handler.postDelayed(look, LOOK_MS) else watched.remove(packageName)
        }
        watched[packageName] = look
        handler.postDelayed(look, LOOK_MS)
    }

    // In front again, where GuardService times it.
    fun back(packageName: String) {
        watched.remove(packageName)?.let(handler::removeCallbacks)
    }

    fun stop() {
        watched.values.forEach(handler::removeCallbacks)
        watched.clear()
    }

    // Whether to look again.
    private fun look(packageName: String, since: Long): Boolean {
        val now = System.currentTimeMillis()
        if (GuardPolicy.inSession(store.current(), packageName, now)) return true
        store.settle()
        return when (seen(events(packageName, since, now))) {
            Seen.GONE -> false
            Seen.BESIDE -> {
                SessionEnd.close(service, packageName)
                false
            }
            Seen.FLOATING -> {
                SessionEnd.pause(service, packageName)
                (store.current().cooldowns[packageName] ?: 0L) > now
            }
        }
    }

    private fun events(packageName: String, since: Long, now: Long): List<UsageTime.Event> {
        val events = service.getSystemService(UsageStatsManager::class.java)
            ?.takeIf { UsageReader.hasAccess(service) }
            ?.queryEvents(since, now) ?: return emptyList()
        val event = UsageEvents.Event()
        val found = mutableListOf<UsageTime.Event>()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.packageName == packageName) {
                found += UsageTime.Event(event.eventType, event.timeStamp, event.className.orEmpty())
            }
        }
        return found
    }

    companion object {
        private const val LOOK_MS = 5_000L
        private const val LOOK_BACK_MS = 15_000L
        private const val STOPPED = 23

        // From each of its screens' last event: still resumed is beside
        // another app, paused but never stopped is a floating window.
        fun seen(events: List<UsageTime.Event>): Seen {
            val last = events.filter { it.type in setOf(UsageTime.RESUMED, UsageTime.PAUSED, STOPPED) }
                .associate { it.activity to it.type }.values
            return when {
                UsageTime.RESUMED in last -> Seen.BESIDE
                UsageTime.PAUSED in last -> Seen.FLOATING
                else -> Seen.GONE
            }
        }
    }
}
