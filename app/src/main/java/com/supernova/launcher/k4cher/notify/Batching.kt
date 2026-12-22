package com.supernova.launcher.k4cher.notify

import android.app.Notification
import com.supernova.launcher.k4cher.CensorLevel
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

// k4cher "entregas": a censored app's notifications are held back
// (snoozed) until the next delivery time and come all together then, not
// one by one through the day. Pure, so the rules are tested apart from
// the listener (NotificationBatcher) and the sheet (DeliverySheet).
object Batching {

    val DEFAULT_TIMES: List<LocalTime> = listOf(LocalTime.NOON, LocalTime.of(EVENING_HOUR, 0))

    // Around a delivery time nothing is held: what the system hands back
    // then is the delivery itself.
    const val WINDOW_MINUTES = 10L

    // Calls, alarms, reminders, events, directions and rides never wait.
    private val URGENT = setOf(
        Notification.CATEGORY_CALL, Notification.CATEGORY_ALARM, Notification.CATEGORY_REMINDER,
        Notification.CATEGORY_EVENT, Notification.CATEGORY_NAVIGATION, Notification.CATEGORY_TRANSPORT
    )

    // The system's own warnings are never an app's to hold.
    private val SYSTEM = setOf("android", "com.android.systemui")

    // What the rules read of a posted notification.
    data class Incoming(
        val packageName: String,
        val level: CensorLevel,
        val ongoing: Boolean,
        val category: String?,
        // The phone, the SMS app and the rest of Essentials: their codes
        // and messages can't wait for a delivery.
        val essential: Boolean = false
    )

    fun encode(times: List<LocalTime>): String =
        times.joinToString(",") { String.format(Locale.ROOT, "%02d:%02d", it.hour, it.minute) }

    // "12:00,18:00", sorted; anything unreadable is skipped, nothing at all
    // falls back to the defaults.
    fun decode(raw: String?): List<LocalTime> {
        val times = raw?.split(',')?.mapNotNull { part ->
            runCatching { LocalTime.parse(part.trim()) }.getOrNull()
        }.orEmpty()
        return times.ifEmpty { DEFAULT_TIMES }.distinct().sorted()
    }

    // Whether [note] waits for the next delivery, [own] being k4cher's
    // own package.
    fun holds(note: Incoming, own: String, now: LocalDateTime, times: List<LocalTime>): Boolean =
        note.level == CensorLevel.CENSORED &&
            !note.essential &&
            !note.ongoing &&
            note.category !in URGENT &&
            note.packageName != own &&
            note.packageName !in SYSTEM &&
            times.isNotEmpty() &&
            !nearDelivery(now, times)

    fun nearDelivery(now: LocalDateTime, times: List<LocalTime>): Boolean =
        times.any { time ->
            val day = now.toLocalDate()
            listOf(day.minusDays(1), day, day.plusDays(1)).any { date ->
                Duration.between(now, date.atTime(time)).abs() <= Duration.ofMinutes(WINDOW_MINUTES)
            }
        }

    // The first delivery after [now], today or tomorrow.
    fun nextDelivery(now: LocalDateTime, times: List<LocalTime>): LocalDateTime {
        val sorted = times.ifEmpty { DEFAULT_TIMES }.sorted()
        val today = sorted.firstOrNull { now.toLocalDate().atTime(it).isAfter(now) }
        return today?.let { now.toLocalDate().atTime(it) } ?: now.toLocalDate().plusDays(1).atTime(sorted.first())
    }

    fun millisUntilNext(now: LocalDateTime, times: List<LocalTime>): Long =
        Duration.between(now, nextDelivery(now, times)).toMillis()

    // The sheet's edits. A time already there isn't added twice, and the
    // last one stays: with none, nothing would ever come.
    fun withTime(times: List<LocalTime>, old: LocalTime?, new: LocalTime): List<LocalTime> =
        ((if (old == null) times else times - old) + new).distinct().sorted()

    fun without(times: List<LocalTime>, time: LocalTime): List<LocalTime> =
        if (times.size <= 1) times else times - time

    // What waits, as apps and how many each: most first, ties in the order
    // they came.
    fun tally(packages: List<String>): List<Pair<String, Int>> =
        packages.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }

    private const val EVENING_HOUR = 18
}
