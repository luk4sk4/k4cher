package com.supernova.launcher.k4cher.usage

import com.supernova.launcher.k4cher.UsageTime
import java.time.LocalDate
import java.time.ZoneId

// k4cher: the phone's use, day by day, from the system's usage events
// (UsageReader reads them). Each app's time on screen, how many times it
// was opened, and how many times the phone was unlocked. A stretch on
// screen across midnight is split between the two days; it counts as an
// open on the day it began. Only one app is on screen at a time: a stretch
// whose pause never came (the app killed, the phone restarted) ends when
// another app comes up or the screen goes off. Pure, so it is tested off
// the device.
object UsageDays {

    // The system's event numbers (UsageEvents.Event), API 28+.
    const val SCREEN_INTERACTIVE = 15
    const val SCREEN_NON_INTERACTIVE = 16
    const val KEYGUARD_SHOWN = 17
    const val KEYGUARD_HIDDEN = 18
    const val DEVICE_SHUTDOWN = 26
    const val DEVICE_STARTUP = 27

    // The system events read: the unlocks, and what ends any app's stretch.
    val SYSTEM_EVENTS = setOf(
        SCREEN_INTERACTIVE, SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN, KEYGUARD_HIDDEN, DEVICE_SHUTDOWN, DEVICE_STARTUP
    )
    private val ENDS_ALL = setOf(SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN, DEVICE_SHUTDOWN, DEVICE_STARTUP)

    // Back on screen this soon after leaving (a permission dialog, a glance
    // at the shade's settings) is still the same open.
    const val SAME_OPEN_MS = 5_000L

    // A phone on and in use records something (an app, the screen, the
    // keyguard) far more often than this; a silence this long means it was
    // off or asleep, and a stretch still open then ends where it fell silent.
    const val SILENCE_MS = 6 * 60 * 60 * 1000L

    data class Day(
        val date: LocalDate,
        // Each app's time on screen that day, by package; unused apps left out.
        val millis: Map<String, Long>,
        // Times each app came to the screen that day, by package.
        val opens: Map<String, Int>,
        val unlocks: Int,
        // Whether the system recorded anything at all that day: a day
        // before the phone kept usage, or with it off, has nothing.
        val recorded: Boolean
    ) {
        val totalMillis: Long get() = millis.values.sum()
    }

    // [apps]: every package's events, tagged with it, oldest first; only
    // [counted]'s are summed, the others only end a stretch by coming up.
    // [system]: the screen, keyguard and restart events (type and time).
    // [days]: consecutive days, oldest first; nothing after [now] counts.
    @Suppress("LongParameterList")
    fun build(
        apps: List<Pair<String, UsageTime.Event>>,
        system: List<UsageTime.Event>,
        days: List<LocalDate>,
        zone: ZoneId,
        now: Long,
        counted: Set<String>? = null
    ): List<Day> {
        if (days.isEmpty()) return emptyList()
        val bounds = days.map { it.atStartOfDay(zone).toInstant().toEpochMilli() } +
            days.last().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val start = bounds.first()
        val silences = silences(listOf(start) + apps.map { it.second.timeMillis } + system.map { it.timeMillis }, now)
        val spans = apps.groupBy({ it.first }, { it.second })
            .filterKeys { counted == null || it in counted }
            .mapValues { (pkg, events) ->
                cut(UsageTime.spans(events, start, now), (endings(pkg, apps, system) + silences).sorted())
            }
        val unlocks = unlockTimes(system)
        return days.mapIndexed { i, date ->
            val from = bounds[i]
            val to = minOf(bounds[i + 1], now)
            val millis = spans.mapValues { (_, list) -> list.sumOf { overlap(it, from, to) } }.filterValues { it > 0 }
            val opens = spans.mapValues { (_, list) -> opensIn(list, from, to) }.filterValues { it > 0 }
            val recorded = system.any { it.timeMillis in from until to } ||
                apps.any { it.second.timeMillis in from until to }
            Day(date, millis, opens, unlocks.count { it in from until to }, recorded)
        }
    }

    // When the phone was unlocked: each time the keyguard went away. A phone
    // with no lock screen at all never shows one, so there the screen
    // coming on is the unlock instead.
    fun unlockTimes(system: List<UsageTime.Event>): List<Long> {
        val keyguard = system.any { it.type == KEYGUARD_SHOWN || it.type == KEYGUARD_HIDDEN }
        val counted = if (keyguard) KEYGUARD_HIDDEN else SCREEN_INTERACTIVE
        return system.filter { it.type == counted }.map { it.timeMillis }
    }

    // When [pkg]'s stretch must have ended: another app coming up, or the
    // screen going off, oldest first.
    private fun endings(pkg: String, apps: List<Pair<String, UsageTime.Event>>, system: List<UsageTime.Event>) =
        apps.filter { it.first != pkg && it.second.type == UsageTime.RESUMED }.map { it.second.timeMillis } +
            system.filter { it.type in ENDS_ALL }.map { it.timeMillis }

    // Each event (or the window's start) followed by SILENCE_MS
    // of nothing, up to [now].
    private fun silences(times: List<Long>, now: Long): List<Long> {
        val sorted = (times + now).sorted()
        return sorted.zipWithNext().filter { (a, b) -> b - a > SILENCE_MS }.map { (a, _) -> a }
    }

    private fun cut(spans: List<UsageTime.Span>, endings: List<Long>): List<UsageTime.Span> = spans.map { span ->
        // The first ending at or after its start.
        val at = endings.binarySearch(span.from).let { if (it >= 0) it else -it - 1 }
        val end = endings.getOrNull(at)?.let { minOf(it, span.to) } ?: span.to
        span.copy(to = end)
    }

    private fun overlap(span: UsageTime.Span, from: Long, to: Long): Long =
        (minOf(span.to, to) - maxOf(span.from, from)).coerceAtLeast(0)

    // The stretches that began in [from, to), joined when one follows the
    // last within SAME_OPEN_MS; one already on screen at the start of the
    // window was opened before it.
    private fun opensIn(spans: List<UsageTime.Span>, from: Long, to: Long): Int {
        var opens = 0
        var lastEnd: Long? = null
        spans.forEach { span ->
            val joined = lastEnd?.let { span.from - it < SAME_OPEN_MS } == true
            if (!span.carried && !joined && span.from in from until to) opens++
            lastEnd = span.to
        }
        return opens
    }
}
