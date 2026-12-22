package com.supernova.launcher.k4cher.campo.habits

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// k4cher CAMPO: a habit of "para hoy". A manual one keeps the days it was
// ticked ([done], ISO dates); the automatic one, "día sin pasarte", keeps
// nothing itself: its days are the book's [HabitBook.autoDays], worked out
// from the phone's use.
@Serializable
data class Habit(
    val id: String,
    val title: String,
    val auto: Boolean = false,
    val done: Set<String> = emptySet()
)

// Every habit, in their order, plus the automatic one's daily limit of time
// in censored apps and its results: day -> whether it stayed under.
@Serializable
data class HabitBook(
    val habits: List<Habit> = emptyList(),
    val limitMinutes: Int = Habits.DEFAULT_LIMIT_MINUTES,
    val autoDays: Map<String, Boolean> = emptyMap()
)

// The rules, pure so they are tested off the device. A streak counts the
// days done in a row up to today; today not done yet doesn't break it until
// the day is over. One bad day a week is forgiven: a day missed (the
// automatic habit over its limit today included) adds nothing but doesn't
// break the streak, unless another was missed in the seven days after it.
object Habits {

    const val MAX = 6
    const val DEFAULT_LIMIT_MINUTES = 120

    enum class Today { DONE, PENDING, MISSED }

    // The first book: the automatic habit alone, so it is there to see.
    fun first(autoId: String, autoTitle: String): HabitBook =
        HabitBook(habits = listOf(Habit(autoId, autoTitle, auto = true)))

    fun doneDays(book: HabitBook, habit: Habit): Set<LocalDate> =
        if (habit.auto) {
            book.autoDays.filterValues { it }.keys.mapNotNull(::parse).toSet()
        } else {
            habit.done.mapNotNull(::parse).toSet()
        }

    private fun parse(day: String): LocalDate? = runCatching { LocalDate.parse(day) }.getOrNull()

    fun streak(done: Set<LocalDate>, today: LocalDate, state: Today): Int {
        var count = if (state == Today.DONE) 1 else 0
        var forgiven = today.takeIf { state == Today.MISSED }
        var day = today.minusDays(1)
        while (day in done || forgiven == null || ChronoUnit.DAYS.between(day, forgiven) >= FORGIVE_DAYS) {
            if (day in done) count++ else forgiven = day
            day = day.minusDays(1)
        }
        return count
    }

    // A manual habit's state today.
    fun manualToday(habit: Habit, today: LocalDate): Today =
        if (today.toString() in habit.done) Today.DONE else Today.PENDING

    // The automatic habit today: time only grows, so once over the limit
    // the day is lost; under it, it waits for midnight.
    fun autoToday(censoredMs: Long, limitMinutes: Int): Today =
        if (censoredMs > limitMinutes * MINUTE_MS) Today.MISSED else Today.PENDING

    fun toggle(book: HabitBook, id: String, today: LocalDate): HabitBook {
        val key = today.toString()
        return book.copy(
            habits = book.habits.map { habit ->
                when {
                    habit.id != id || habit.auto -> habit
                    key in habit.done -> habit.copy(done = habit.done - key)
                    else -> habit.copy(done = habit.done + key)
                }
            }
        )
    }

    // The automatic habit's results for days already over, kept once known
    // so a streak outlives the system's few days of usage history. A day
    // already settled stays as it was, even if the limit changes later.
    fun settle(book: HabitBook, censoredByDay: Map<LocalDate, Long>, today: LocalDate): HabitBook {
        val fresh = censoredByDay
            .filterKeys { it < today && it.toString() !in book.autoDays }
            .map { (day, ms) -> day.toString() to (ms <= book.limitMinutes * MINUTE_MS) }
        return if (fresh.isEmpty()) book else book.copy(autoDays = book.autoDays + fresh)
    }

    // What the edit sheet hands back: the habits in their new order, names
    // trimmed and blank ones dropped, the automatic one at most once, no
    // more than MAX. Ticks and results are kept.
    fun edited(book: HabitBook, draft: List<Habit>, limitMinutes: Int): HabitBook {
        val kept = draft
            .map { it.copy(title = it.title.trim()) }
            .filter { it.auto || it.title.isNotEmpty() }
            .distinctBy { if (it.auto) AUTO_KEY else it.id }
            .take(MAX)
        return book.copy(habits = kept, limitMinutes = limitMinutes)
    }

    fun move(list: List<Habit>, id: String, up: Boolean): List<Habit> {
        val at = list.indexOfFirst { it.id == id }
        val to = if (up) at - 1 else at + 1
        if (at < 0 || to !in list.indices) return list
        return list.toMutableList().apply { add(to, removeAt(at)) }
    }

    private const val MINUTE_MS = 60_000L
    private const val FORGIVE_DAYS = 7L
    private const val AUTO_KEY = "auto"
}
