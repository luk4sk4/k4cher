package com.supernova.launcher.k4cher.guard

import android.graphics.Typeface
import android.text.format.DateFormat
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.supernova.launcher.AppLanguage
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.ui.Sheets
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle

// k4cher: a schedule's sheet, the way a task's is (TaskSheet): the name,
// from and to on time pickers, the days as their letters to tick, Borrar
// and guardar. A stretch past midnight is fine: "23:00 a 07:00".
class ScheduleSheet(
    private val activity: FragmentActivity,
    private val onSave: (Schedule) -> Unit,
    private val onDelete: (String) -> Unit
) {
    fun open(schedule: Schedule, isNew: Boolean) {
        val dialog = Sheets.open(activity)
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.view_k4cher_schedule_sheet, FrameLayout(activity), false)
        dialog.setContentView(view)
        dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.background = null
        dialog.window?.navigationBarColor = activity.getColor(R.color.campo_page_calendar)
        FieldDrawable.paint(view, R.color.campo_page_calendar, blurDp = BLUR_DP, cornerDp = CORNER_DP)
        val editing = Editing(view, schedule)
        view.findViewById<View>(R.id.scheduleDelete).apply {
            visibility = if (isNew) View.INVISIBLE else View.VISIBLE
            setOnClickListener {
                onDelete(schedule.id)
                dialog.dismiss()
            }
        }
        view.findViewById<View>(R.id.scheduleSave).setOnClickListener {
            onSave(editing.result())
            dialog.dismiss()
        }
        dialog.show()
    }

    private inner class Editing(view: View, private var schedule: Schedule) {
        private val name: EditText = view.findViewById(R.id.scheduleName)
        private val from: TextView = view.findViewById(R.id.scheduleFromValue)
        private val to: TextView = view.findViewById(R.id.scheduleToValue)
        private val days: LinearLayout = view.findViewById(R.id.scheduleDays)

        init {
            name.setText(schedule.name)
            view.findViewById<View>(R.id.scheduleFrom).setOnClickListener {
                pick(schedule.startMinute) { schedule = schedule.copy(startMinute = it) }
            }
            view.findViewById<View>(R.id.scheduleTo).setOnClickListener {
                pick(schedule.endMinute) { schedule = schedule.copy(endMinute = it) }
            }
            fillDays()
            show()
        }

        fun result(): Schedule = schedule.copy(
            name = name.text.toString().trim().ifEmpty { activity.getString(R.string.k4cher_schedule_name_hint) }
        )

        private fun fillDays() {
            val locale = AppLanguage.locale(activity)
            val density = activity.resources.displayMetrics.density
            DayOfWeek.entries.forEach { day ->
                days.addView(
                    TextView(activity).apply {
                        text = day.getDisplayName(TextStyle.NARROW, locale)
                        contentDescription = day.getDisplayName(TextStyle.FULL, locale)
                        typeface = Typeface.SERIF
                        textSize = DAY_SP
                        gravity = Gravity.CENTER
                        setTextColor(activity.getColor(R.color.campo_ink))
                        minHeight = (MIN_TOUCH_DP * density).toInt()
                        setOnClickListener {
                            val on = day in schedule.days
                            schedule = schedule.copy(days = if (on) schedule.days - day else schedule.days + day)
                            show()
                        }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                )
            }
        }

        private fun show() {
            from.text = CampoDates.time(activity, timeOf(schedule.startMinute))
            to.text = CampoDates.time(activity, timeOf(schedule.endMinute))
            DayOfWeek.entries.forEachIndexed { i, day ->
                val chip = days.getChildAt(i)
                val on = day in schedule.days
                chip.alpha = if (on) 1f else UNPICKED
                chip.isSelected = on
                chip.setBackgroundResource(if (on) R.drawable.campo_underline else R.drawable.campo_row_press)
            }
        }

        private fun pick(minute: Int, set: (Int) -> Unit) {
            val picker = MaterialTimePicker.Builder()
                .setTheme(R.style.ThemeOverlay_Campo_TimePicker)
                .setTimeFormat(if (DateFormat.is24HourFormat(activity)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
                .setHour(minute / Schedule.MINUTES_PER_HOUR)
                .setMinute(minute % Schedule.MINUTES_PER_HOUR)
                .build()
            picker.addOnPositiveButtonClickListener {
                set(picker.hour * Schedule.MINUTES_PER_HOUR + picker.minute)
                show()
            }
            picker.show(activity.supportFragmentManager, PICKER_TAG)
        }
    }

    private companion object {
        const val BLUR_DP = 2f
        const val CORNER_DP = 24f
        const val DAY_SP = 18f
        const val MIN_TOUCH_DP = 44f
        const val UNPICKED = 0.45f
        const val PICKER_TAG = "k4cher.schedule.time"

        fun timeOf(minute: Int): LocalTime =
            LocalTime.of(minute / Schedule.MINUTES_PER_HOUR, minute % Schedule.MINUTES_PER_HOUR)
    }
}
