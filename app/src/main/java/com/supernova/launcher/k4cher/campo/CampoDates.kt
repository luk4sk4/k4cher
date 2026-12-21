package com.supernova.launcher.k4cher.campo

import android.content.Context
import android.widget.TextClock
import androidx.core.widget.doAfterTextChanged
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

// k4cher CAMPO: days and times as its pages say them, in the launcher's own
// language (AppFormat): "18:30", "13 dic", "hoy, domingo 20", "lun 21".
internal object CampoDates {

    fun millis(day: LocalDate, time: LocalTime = LocalTime.MIDNIGHT): Long =
        day.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun time(context: Context, time: LocalTime): String =
        AppFormat.time(context, millis(LocalDate.now(), time))

    // "13 dic".
    fun short(context: Context, day: LocalDate): String =
        AppFormat.date(context, millis(day), AppFormat.MONTH_DAY).trimEnd('.')

    // "ayer" for yesterday, else "13 dic".
    fun past(context: Context, day: LocalDate, today: LocalDate): String =
        if (day == today.minusDays(1)) context.getString(R.string.k4cher_campo_yesterday) else short(context, day)

    // "lun 21".
    fun weekdayDay(context: Context, day: LocalDate): String =
        AppFormat.date(context, millis(day), WEEKDAY_DAY).replace(".", "").replace(",", "")

    // "lunes 21 dic", as the home's clock field says it.
    fun fullDay(context: Context, day: LocalDate): String =
        AppFormat.date(context, millis(day), FULL_DAY_MONTH).replace(",", "")

    // "hoy, domingo 20", "mañana, lunes 21", or "martes 22 dic" further off.
    fun named(context: Context, day: LocalDate, today: LocalDate): String {
        val near = when (day) {
            today -> context.getString(R.string.k4cher_campo_today)
            today.plusDays(1) -> context.getString(R.string.k4cher_campo_tomorrow)
            else -> null
        }
        val full = AppFormat.date(context, millis(day), if (near == null) FULL_DAY_MONTH else FULL_DAY)
            .replace(",", "")
        return near?.let { context.getString(R.string.k4cher_campo_day_named, it, full) } ?: full
    }

    // A TextClock showing today's date, "lunes 21 dic", in the launcher's
    // language. TextClock names days and months in the process's default
    // locale, which is the phone's when the process was started for a
    // service (the guard, the notification listener) rather than a screen:
    // the date came out as "MONDAY 21 DEC" beside Spanish text. So the clock
    // shows today's date as literal text, written here, and writes it again
    // on the first tick of a new day.
    fun keepDay(clock: TextClock, skeleton: String) {
        var shown: LocalDate? = null
        fun write() {
            val today = LocalDate.now()
            if (today == shown) return
            shown = today
            val text = AppFormat.date(clock.context, millis(today), skeleton).replace(",", "")
            val literal = "'" + text.replace("'", "''") + "'"
            clock.format12Hour = literal
            clock.format24Hour = literal
        }
        write()
        clock.doAfterTextChanged { write() }
    }

    // "diciembre", standalone.
    fun month(context: Context, day: LocalDate): String =
        AppFormat.date(context, millis(day), MONTH)

    private const val WEEKDAY_DAY = "EEEd"
    private const val FULL_DAY = "EEEEd"
    const val FULL_DAY_MONTH = "EEEEdMMM"
    private const val MONTH = "LLLL"
}
