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
    fun foregroundMillis(events: List<Event>, start: Long, now: Long): Long =
        spans(events, start, now).sumOf { it.millis }

    // One stretch on screen, [from] to [to]. [carried]: already on screen
    // at the window's start, so not an open made inside it.
    data class Span(val from: Long, val to: Long, val carried: Boolean = false) {
        val millis: Long get() = (to - from).coerceAtLeast(0)
    }

    // The app's stretches on screen since [start], oldest first, the last
    // one cut at [now] if it is still open.
    fun spans(events: List<Event>, start: Long, now: Long): List<Span> {
        val tracker = Tracker(start)
        events.forEach(tracker::take)
        return tracker.spans(now)
    }

    // Every app's time on screen since [start], from one stream of events
    // tagged with their package, oldest first: each app is summed apart.
    fun foregroundByPackage(events: List<Pair<String, Event>>, start: Long, now: Long): Map<String, Long> =
        events.groupBy({ it.first }, { it.second }).mapValues { (_, mine) -> foregroundMillis(mine, start, now) }

    private class Tracker(private val start: Long) {
        private val spans = mutableListOf<Span>()
        private val resumed = mutableSetOf<String>()
        private val seen = mutableSetOf<String>()
        private var openedAt: Long? = null
        private var carried = false

        fun take(event: Event) {
            when (event.type) {
                RESUMED -> resume(event)
                PAUSED -> pause(event)
                else -> return
            }
            seen += event.activity
        }

        private fun resume(event: Event) {
            if (resumed.isEmpty()) {
                openedAt = event.timeMillis
                carried = false
            }
            resumed += event.activity
        }

        private fun pause(event: Event) {
            if (event.activity !in seen && resumed.isEmpty()) {
                openedAt = start
                carried = true
            }
            resumed -= event.activity
            if (resumed.isNotEmpty()) return
            openedAt?.let { spans += Span(it, maxOf(it, event.timeMillis), carried) }
            openedAt = null
        }

        fun spans(now: Long): List<Span> =
            spans + listOfNotNull(openedAt?.let { Span(it, maxOf(it, now), carried) })
    }

    // Whole hours and the minutes left over, rounded down.
    fun hoursAndMinutes(millis: Long): Pair<Long, Long> {
        val minutes = millis / MINUTE_MS
        return minutes / MINUTES_PER_HOUR to minutes % MINUTES_PER_HOUR
    }

    private const val MINUTE_MS = 60_000L
    private const val MINUTES_PER_HOUR = 60L
}
