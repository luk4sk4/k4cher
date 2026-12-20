package com.supernova.launcher.k4cher.campo.calendar

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.campo.FieldDrawable
import java.time.LocalDate

// What the calendar page shows for one chosen day.
internal data class CalendarDay(
    val selected: LocalDate,
    val today: LocalDate,
    val week: List<Pair<LocalDate, Boolean>>,
    val allDay: List<DayEvent>,
    val timed: List<Pair<DayEvent, DayLayout.Span>>,
    val next: List<Pair<LocalDate, List<DayEvent>>>
)

// k4cher CAMPO: the calendar page's views, filled from a CalendarDay.
internal class CalendarViews(
    private val context: Context,
    view: View,
    private val onPick: (LocalDate) -> Unit,
    onEvent: (DayEvent) -> Unit
) {
    private val density = context.resources.displayMetrics.density
    private val month: TextView = view.findViewById(R.id.campoCalMonth)
    private val week: LinearLayout = view.findViewById(R.id.campoCalWeek)
    private val allDay: LinearLayout = view.findViewById(R.id.campoCalAllDay)
    private val day: DayFieldView = view.findViewById(R.id.campoCalDay)
    private val next: LinearLayout = view.findViewById(R.id.campoCalNext)
    private val body: List<View> = listOf(week, allDay, day, next)
    private val permission: View = view.findViewById(R.id.campoCalPermission)
    private val bandColors = intArrayOf(R.color.campo_event_2, R.color.campo_event_3, R.color.campo_event_1)

    init {
        FieldDrawable.paint(next, R.color.campo_next_days, blurDp = NEXT_BLUR_DP)
        FieldDrawable.paint(permission, R.color.campo_page_calendar)
        day.onEventTap = onEvent
    }

    fun showPermission(needed: Boolean) {
        permission.visibility = if (needed) View.VISIBLE else View.GONE
        body.forEach { it.visibility = if (needed) View.GONE else View.VISIBLE }
        if (needed) month.text = CampoDates.month(context, LocalDate.now())
    }

    fun render(model: CalendarDay) {
        month.text = CampoDates.month(context, model.selected)
        week.removeAllViews()
        model.week.forEach { (date, busy) -> week.addView(dayCell(date, busy, model), cellParams()) }
        allDay.removeAllViews()
        model.allDay.forEachIndexed { i, event -> allDay.addView(allDayBand(event, i)) }
        day.show(model.timed, today = model.selected == model.today)
        while (next.childCount > 1) next.removeViewAt(next.childCount - 1)
        model.next.forEach { (date, events) -> next.addView(nextRow(date, events)) }
    }

    private fun cellParams() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
        val gap = (CELL_GAP_DP * density).toInt()
        setMargins(gap, 0, gap, 0)
    }

    private fun dayCell(date: LocalDate, busy: Boolean, model: CalendarDay): View {
        val selected = date == model.selected
        val ink = context.getColor(if (selected) R.color.campo_bg else R.color.campo_ink)
        val letter = TextView(context).apply {
            text = AppFormat.date(context, CampoDates.millis(date), WEEKDAY_LETTER)
            textSize = LETTER_SP
            letterSpacing = LETTER_SPACING
            alpha = LETTER_ALPHA
            gravity = Gravity.CENTER
            setTextColor(ink)
        }
        val number = TextView(context).apply {
            text = AppFormat.number(context, date.dayOfMonth)
            textSize = NUMBER_SP
            typeface = android.graphics.Typeface.SERIF
            gravity = Gravity.CENTER
            setTextColor(ink)
        }
        val dot = View(context).apply {
            setBackgroundResource(R.drawable.campo_dot)
            visibility = if (busy) View.VISIBLE else View.INVISIBLE
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = (CELL_PAD_DP * density).toInt()
            setPadding(0, pad, 0, pad)
            when {
                selected -> setBackgroundResource(R.drawable.campo_day_selected)
                date == model.today -> setBackgroundResource(R.drawable.campo_day_today)
            }
            contentDescription = CampoDates.named(context, date, model.today)
            addView(letter)
            addView(number)
            val size = (DOT_DP * density).toInt()
            addView(dot, LinearLayout.LayoutParams(size, size).apply { topMargin = size })
            setOnClickListener { onPick(date) }
        }
    }

    private fun allDayBand(event: DayEvent, index: Int): View = TextView(context).apply {
        text = event.title
        textSize = ALL_DAY_SP
        typeface = android.graphics.Typeface.SERIF
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(context.getColor(R.color.campo_ink))
        val padX = (BAND_PAD_X_DP * density).toInt()
        val padY = (BAND_PAD_Y_DP * density).toInt()
        setPadding(padX, padY, padX, padY)
        FieldDrawable.paint(this, bandColors[index % bandColors.size], BAND_BLUR_DP, BAND_CORNER_DP)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (BAND_GAP_DP * density).toInt() }
    }

    // "lun 21   09:00 Control · 13:00 tutoría", or "libre", dimmed.
    private fun nextRow(date: LocalDate, events: List<DayEvent>): View {
        val label = TextView(context).apply {
            text = CampoDates.weekdayDay(context, date)
            alpha = DAY_ALPHA
            line(this)
            setTypeface(typeface, android.graphics.Typeface.ITALIC)
        }
        val summary = events.joinToString(SEPARATOR) { event ->
            if (event.allDay) event.title else "${AppFormat.time(context, event.beginMs)} ${event.title}"
        }.ifEmpty { context.getString(R.string.k4cher_campo_day_free) }
        val text = TextView(context).apply {
            this.text = summary
            line(this)
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            if (events.isEmpty()) alpha = FREE_ALPHA
            val column = (DAY_COLUMN_DP * density).toInt()
            addView(label, LinearLayout.LayoutParams(column, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(text, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun line(view: TextView) {
        view.textSize = NEXT_SP
        view.typeface = android.graphics.Typeface.SERIF
        view.maxLines = 1
        view.ellipsize = TextUtils.TruncateAt.END
        view.setTextColor(context.getColor(R.color.campo_ink))
        view.setLineSpacing(0f, NEXT_LINE_SPACING)
    }

    private companion object {
        const val WEEKDAY_LETTER = "EEEEE"
        const val SEPARATOR = " · "
        const val CELL_GAP_DP = 2f
        const val CELL_PAD_DP = 6f
        const val DOT_DP = 4f
        const val LETTER_SP = 9f
        const val LETTER_SPACING = 0.12f
        const val LETTER_ALPHA = 0.6f
        const val NUMBER_SP = 18f
        const val ALL_DAY_SP = 13f
        const val BAND_PAD_X_DP = 8f
        const val BAND_PAD_Y_DP = 3f
        const val BAND_GAP_DP = 3f
        const val BAND_BLUR_DP = 1.2f
        const val BAND_CORNER_DP = 4f
        const val NEXT_BLUR_DP = 4f
        const val NEXT_SP = 15f
        const val NEXT_LINE_SPACING = 1.25f
        const val DAY_COLUMN_DP = 64f
        const val DAY_ALPHA = 0.7f
        const val FREE_ALPHA = 0.4f
    }
}
