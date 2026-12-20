package com.supernova.launcher.k4cher.campo.tasks

import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.ui.Sheets
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

// k4cher CAMPO: the sheet a long press on a task slides up, in the task
// page's colour: the title, the day (a date picker) and an optional time (a
// time picker, or none), Borrar and guardar. Opened through Sheets, so a
// Home press takes it down with the rest.
internal class TaskSheet(
    private val activity: FragmentActivity,
    private val onSave: (String, TaskList.Draft) -> Unit,
    private val onDelete: (String) -> Unit
) {

    fun open(task: Task) {
        val dialog = Sheets.open(activity)
        val view = LayoutInflater.from(activity).inflate(R.layout.view_campo_task_sheet, FrameLayout(activity), false)
        dialog.setContentView(view)
        // The sheet's own surface would show round the soft field.
        dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.background = null
        dialog.window?.navigationBarColor = activity.getColor(R.color.campo_page_tasks)
        FieldDrawable.paint(view, R.color.campo_page_tasks, blurDp = BLUR_DP, cornerDp = CORNER_DP)
        val editing = Editing(view, task)
        view.findViewById<View>(R.id.campoSheetDelete).setOnClickListener {
            onDelete(task.id)
            dialog.dismiss()
        }
        view.findViewById<View>(R.id.campoSheetSave).setOnClickListener {
            onSave(task.id, editing.draft())
            dialog.dismiss()
        }
        dialog.show()
    }

    // The day and time as picked so far, shown on their rows.
    private inner class Editing(view: View, task: Task) {
        private val title: EditText = view.findViewById(R.id.campoSheetTitle)
        private val dayValue: TextView = view.findViewById(R.id.campoSheetDayValue)
        private val timeValue: TextView = view.findViewById(R.id.campoSheetTimeValue)
        private val clear: View = view.findViewById(R.id.campoSheetTimeClear)
        private var day = task.date
        private var time = task.time

        init {
            title.setText(task.title)
            view.findViewById<View>(R.id.campoSheetDay).setOnClickListener { pickDay() }
            view.findViewById<View>(R.id.campoSheetTime).setOnClickListener { pickTime() }
            clear.setOnClickListener {
                time = null
                show()
            }
            show()
        }

        fun draft() = TaskList.Draft(title.text.toString(), day, time)

        private fun show() {
            dayValue.text = CampoDates.named(activity, day, LocalDate.now())
            timeValue.text = time?.let { CampoDates.time(activity, it) }
                ?: activity.getString(R.string.k4cher_campo_task_no_time)
            timeValue.alpha = if (time == null) NO_TIME_ALPHA else 1f
            clear.visibility = if (time == null) View.GONE else View.VISIBLE
        }

        // The picker works in UTC midnights.
        private fun pickDay() {
            val picker = MaterialDatePicker.Builder.datePicker()
                .setTheme(R.style.ThemeOverlay_Campo_DatePicker)
                .setTitleText(R.string.k4cher_campo_task_day)
                .setSelection(day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
                .build()
            picker.addOnPositiveButtonClickListener { picked ->
                day = Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate()
                show()
            }
            picker.show(activity.supportFragmentManager, PICKER_TAG)
        }

        private fun pickTime() {
            val from = time ?: LocalTime.now().withMinute(0).plusHours(1)
            val picker = MaterialTimePicker.Builder()
                .setTheme(R.style.ThemeOverlay_Campo_TimePicker)
                .setTimeFormat(if (DateFormat.is24HourFormat(activity)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
                .setHour(from.hour)
                .setMinute(from.minute)
                .setTitleText(R.string.k4cher_campo_task_time)
                .build()
            picker.addOnPositiveButtonClickListener {
                time = LocalTime.of(picker.hour, picker.minute)
                show()
            }
            picker.show(activity.supportFragmentManager, PICKER_TAG)
        }
    }

    private companion object {
        const val BLUR_DP = 2f
        const val CORNER_DP = 24f
        const val NO_TIME_ALPHA = 0.55f
        const val PICKER_TAG = "k4cher_campo_task_picker"
    }
}
