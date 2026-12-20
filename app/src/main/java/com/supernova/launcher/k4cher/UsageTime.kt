package com.supernova.launcher.k4cher

// k4cher: how long an app has been on screen today, from the system's
// usage events (UsageStatsManager.queryEvents). queryUsageStats' daily
// buckets don't start at midnight, so the time is summed from the events.
object UsageTime {

    // The two event types that matter, as UsageEvents.Event numbers them
    // (ACTIVITY_RESUMED and ACTIVITY_PAUSED).
    const val RESUMED = 1
    const val PAUSED = 2

    // [activity] tells its activities apart: the app is on screen while
    // any of them is resumed.
    data class Event(val type: Int, val timeMillis: Long, val activity: String = "")

    // The app's events since [start], oldest first. A pause of an activity
    // never seen resuming (on screen since before [start]) counts from
    // [start]; still on screen at [now] counts up to [now].
    fun foregroundMillis(events: List<Event>, start: Long, now: Long): Long {
        val tracker = Tracker(start)
        events.forEach(tracker::take)
        return tracker.total(now)
    }

    // Every app's time on screen since [start], from one stream of events
    // tagged with their package, oldest first: each app is summed apart.
    fun foregroundByPackage(events: List<Pair<String, Event>>, start: Long, now: Long): Map<String, Long> =
        events.groupBy({ it.first }, { it.second }).mapValues { (_, mine) -> foregroundMillis(mine, start, now) }

    private class Tracker(private val start: Long) {
        private var total = 0L
        private val resumed = mutableSetOf<String>()
        private val seen = mutableSetOf<String>()
        private var openedAt: Long? = null

        fun take(event: Event) {
            when (event.type) {
                RESUMED -> resume(event)
                PAUSED -> pause(event)
                else -> return
            }
            seen += event.activity
        }

        private fun resume(event: Event) {
            if (resumed.isEmpty()) openedAt = event.timeMillis
            resumed += event.activity
        }

        private fun pause(event: Event) {
            if (event.activity !in seen && resumed.isEmpty()) openedAt = start
            resumed -= event.activity
            if (resumed.isNotEmpty()) return
            openedAt?.let { total += (event.timeMillis - it).coerceAtLeast(0) }
            openedAt = null
        }

        fun total(now: Long): Long = total + (openedAt?.let { (now - it).coerceAtLeast(0) } ?: 0L)
    }

    // Whole hours and the minutes left over, rounded down.
    fun hoursAndMinutes(millis: Long): Pair<Long, Long> {
        val minutes = millis / MINUTE_MS
        return minutes / MINUTES_PER_HOUR to minutes % MINUTES_PER_HOUR
    }

    private const val MINUTE_MS = 60_000L
    private const val MINUTES_PER_HOUR = 60L
}
