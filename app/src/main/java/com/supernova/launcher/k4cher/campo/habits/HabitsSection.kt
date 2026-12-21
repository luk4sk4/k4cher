package com.supernova.launcher.k4cher.campo.habits

import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.UsageReader
import com.supernova.launcher.k4cher.campo.habits.Habits.Today
import com.supernova.launcher.k4cher.usage.UsageActivity
import com.supernova.launcher.k4cher.usage.UsageFigures
import com.supernova.launcher.k4cher.usage.UsageTexts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

// k4cher CAMPO para hoy: the habits, under the tasks. A tap on a box ticks
// today; the automatic habit ("día sin pasarte") ticks itself at midnight
// if the day's time in censored apps stayed under its limit, and says how
// today goes meanwhile ("47 min de 2 h"); a tap on it opens the uso
// screen. Its past days are read from the phone's use each time the page
// shows (Habits.settle), so they come out right even if the launcher was
// never opened at midnight. "editar" or a long press opens HabitSheet.
internal class HabitsSection(private val activity: FragmentActivity, view: View) {

    private val store = HabitStore.get(activity)
    private val list: LinearLayout = view.findViewById(R.id.campoHabitsList)
    private val empty: View = view.findViewById(R.id.campoHabitsEmpty)
    private val sheet = HabitSheet(activity) { draft, limit -> store.update { Habits.edited(it, draft, limit) } }

    // Today's time in censored apps; null without usage access.
    private var censoredToday: Long? = null

    init {
        view.findViewById<View>(R.id.campoHabitsEdit).setOnClickListener { openSheet() }
        empty.setOnClickListener { openSheet() }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                store.book.filterNotNull().collect(::render)
            }
        }
    }

    private fun openSheet() {
        store.book.value?.let(sheet::open)
    }

    // The page came into view: the automatic habit's days, read again.
    fun onShown() {
        activity.lifecycleScope.launch {
            val today = LocalDate.now()
            val byDay = withContext(Dispatchers.IO) {
                val apps = UsageReader.launchableApps(activity)
                val focus = FocusStore.get(activity)
                UsageReader.days(activity, apps.keys, UsageTexts.WEEK)
                    ?.associate { it.date to UsageFigures.censoredMillis(it.millis, focus::levelOf) }
            }
            censoredToday = byDay?.get(today)
            if (byDay != null) store.update { Habits.settle(it, byDay, today) }
            store.book.value?.let(::render)
        }
    }

    private fun render(book: HabitBook) {
        list.removeAllViews()
        empty.visibility = if (book.habits.isEmpty()) View.VISIBLE else View.GONE
        val inflater = LayoutInflater.from(activity)
        val today = LocalDate.now()
        book.habits.forEach { habit ->
            val row = inflater.inflate(R.layout.view_campo_habit_row, list, false)
            bind(row, book, habit, today)
            list.addView(row)
        }
    }

    private fun bind(row: View, book: HabitBook, habit: Habit, today: LocalDate) {
        val state = if (habit.auto) autoState(book) else Habits.manualToday(habit, today)
        val streak = Habits.streak(Habits.doneDays(book, habit), today, state)
        row.findViewById<TextView>(R.id.campoHabitTitle).text = habit.title
        row.findViewById<TowerView>(R.id.campoHabitTower).setStreak(streak, state == Today.DONE)
        row.findViewById<TextView>(R.id.campoHabitCount).apply {
            text = if (streak > 0) AppFormat.number(activity, streak) else ""
            contentDescription = resources.getQuantityString(
                R.plurals.k4cher_habit_streak, streak, AppFormat.number(activity, streak)
            )
        }
        row.findViewById<View>(R.id.campoHabitBoxMark).apply {
            val done = state == Today.DONE
            setBackgroundResource(if (done) R.drawable.campo_task_box_done else R.drawable.campo_task_box)
            alpha = if (habit.auto) AUTO_BOX_ALPHA else 1f
        }
        row.alpha = if (state == Today.MISSED) MISSED_ALPHA else 1f
        val detail = row.findViewById<TextView>(R.id.campoHabitDetail)
        detail.text = if (habit.auto) autoDetail(book, state) else null
        detail.visibility = if (habit.auto) View.VISIBLE else View.GONE
        val box = row.findViewById<View>(R.id.campoHabitBox)
        if (habit.auto) {
            box.isClickable = false
            box.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            row.setOnClickListener { UsageActivity.open(activity) }
        } else {
            box.contentDescription = activity.getString(
                if (state == Today.DONE) R.string.k4cher_habit_mark_undone else R.string.k4cher_habit_mark_done
            )
            box.setOnClickListener { store.update { Habits.toggle(it, habit.id, LocalDate.now()) } }
            row.setOnClickListener(null)
            row.isClickable = false
        }
        row.setOnLongClickListener {
            sheet.open(book)
            true
        }
    }

    private fun autoState(book: HabitBook): Today =
        censoredToday?.let { Habits.autoToday(it, book.limitMinutes) } ?: Today.PENDING

    private fun autoDetail(book: HabitBook, state: Today): String {
        val spent = censoredToday ?: return activity.getString(R.string.k4cher_habit_auto_access)
        val limit = UsageTexts.duration(activity, book.limitMinutes * MINUTE_MS)
        val used = UsageTexts.duration(activity, spent)
        return activity.getString(
            if (state == Today.MISSED) R.string.k4cher_habit_auto_missed else R.string.k4cher_habit_auto_today,
            used,
            limit
        )
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val AUTO_BOX_ALPHA = 0.5f
        const val MISSED_ALPHA = 0.55f
    }
}
