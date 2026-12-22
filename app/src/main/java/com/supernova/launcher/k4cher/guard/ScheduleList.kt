package com.supernova.launcher.k4cher.guard

import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import com.supernova.launcher.AppLanguage
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ActivityK4cherFocusBinding
import com.supernova.launcher.k4cher.campo.CampoDates
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.UUID

// k4cher: the schedules, one line each ("noche · 23:00–07:00 · L M X J"),
// a tap to edit it in its sheet and a word to switch it on or off; then
// "+ horario", which starts from a night on weekdays.
class ScheduleList(private val activity: FragmentActivity, private val binding: ActivityK4cherFocusBinding) {

    private val store = GuardStore.get(activity)
    private val sheet = ScheduleSheet(activity, ::save, ::delete)

    init {
        binding.focusScheduleAdd.setOnClickListener {
            val night = Schedule(
                UUID.randomUUID().toString(), activity.getString(R.string.k4cher_schedule_night),
                NIGHT_START, NIGHT_END, Schedule.EVERY_DAY - DayOfWeek.FRIDAY - DayOfWeek.SATURDAY
            )
            sheet.open(night, isNew = true)
        }
    }

    fun render(schedules: List<Schedule>) {
        val list = binding.focusScheduleList
        list.removeAllViews()
        schedules.forEach { list.addView(row(it)) }
    }

    private fun row(schedule: Schedule): LinearLayout {
        val density = activity.resources.displayMetrics.density
        val line = TextView(activity, null, 0, R.style.CampoLine).apply {
            text = describe(schedule)
            textSize = LINE_SP
            alpha = if (schedule.on) 1f else OFF
            setOnClickListener {
                if (!GuardLock.refusesSchedule(activity, schedule.id)) sheet.open(schedule, isNew = false)
            }
            setBackgroundResource(R.drawable.campo_row_press)
            minHeight = (MIN_TOUCH_DP * density).toInt()
            gravity = Gravity.CENTER_VERTICAL
        }
        val toggle = TextView(activity, null, 0, R.style.CampoLabel).apply {
            setText(if (schedule.on) R.string.k4cher_schedule_on else R.string.k4cher_schedule_off)
            setBackgroundResource(R.drawable.campo_row_press)
            minHeight = (MIN_TOUCH_DP * density).toInt()
            gravity = Gravity.CENTER
            val pad = (PAD_DP * density).toInt()
            setPadding(pad, 0, pad, 0)
            setOnClickListener { save(schedule.copy(on = !schedule.on)) }
        }
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(line, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(toggle)
        }
    }

    // "noche · 23:00–07:00 · L M X J D"
    private fun describe(s: Schedule): String {
        val locale = AppLanguage.locale(activity)
        val days = DayOfWeek.entries.filter { it in s.days }.joinToString(" ") {
            it.getDisplayName(TextStyle.NARROW, locale)
        }
        val from = CampoDates.time(activity, time(s.startMinute))
        val to = CampoDates.time(activity, time(s.endMinute))
        return listOf(s.name, "$from–$to", days.ifEmpty { activity.getString(R.string.k4cher_schedule_no_days) })
            .joinToString(" · ")
    }

    private fun time(minute: Int) = LocalTime.of(minute / Schedule.MINUTES_PER_HOUR, minute % Schedule.MINUTES_PER_HOUR)

    private fun save(schedule: Schedule) {
        if (GuardLock.refusesSchedule(activity, schedule.id)) return
        store.update { state ->
            val others = state.schedules.filterNot { it.id == schedule.id }
            val index = state.schedules.indexOfFirst { it.id == schedule.id }
            val next = if (index < 0) others + schedule else others.toMutableList().apply { add(index, schedule) }
            state.copy(schedules = next)
        }
    }

    private fun delete(id: String) {
        if (GuardLock.refusesSchedule(activity, id)) return
        store.update { state -> state.copy(schedules = state.schedules.filterNot { it.id == id }) }
    }

    private companion object {
        const val NIGHT_START = 23 * 60
        const val NIGHT_END = 7 * 60
        const val LINE_SP = 16f
        const val OFF = 0.5f
        const val MIN_TOUCH_DP = 48f
        const val PAD_DP = 12f
    }
}
