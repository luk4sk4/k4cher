package com.supernova.launcher.k4cher.campo

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.StyleSpan
import android.view.View
import android.widget.TextClock
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.AppFormat
import com.supernova.launcher.AppLanguage
import com.supernova.launcher.R
import com.supernova.launcher.feed.CalendarCardSource
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.UsageReader
import com.supernova.launcher.k4cher.campo.lock.LockScreen
import com.supernova.launcher.k4cher.campo.reading.ReadingStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// k4cher CAMPO: the clock field at the top of the home. The clock and the
// date, the next calendar event, and the field's colour, which warms from
// blue-grey to rust with today's time in censored apps.
internal class CampoClock(private val activity: ComponentActivity, root: View) {

    private val density = activity.resources.displayMetrics.density
    private val field = FieldDrawable(BLUR_DP * density, CORNER_DP * density).apply {
        setColors(CampoWarmth.gradient(0f), CampoWarmth.STOPS)
    }
    private val date: TextClock = root.findViewById(R.id.campoDate)
    private val next: TextView = root.findViewById(R.id.campoNext)

    val calendar = CalendarCardSource(activity, activity.lifecycleScope)

    // The last calendar state, so the line can be redrawn without a new query.
    private var lastCalendar: CalendarCardSource.CalendarState? = null

    init {
        root.findViewById<View>(R.id.campoClockField).background = field
        val skeleton = DateFormat.getBestDateTimePattern(AppLanguage.locale(activity), "EEEEdMMM").replace(",", "")
        date.format12Hour = skeleton
        date.format24Hour = skeleton
        // The clock re-sets its text on every tick: redraw the next-event line
        // with it, so "mañana" turns into today at midnight and an event that
        // has begun gives way to the next one.
        date.doAfterTextChanged { renderCalendar(lastCalendar) }
    }

    fun renderCalendar(state: CalendarCardSource.CalendarState?) {
        lastCalendar = state
        val now = System.currentTimeMillis()
        val event = (state as? CalendarCardSource.CalendarState.Events)?.events?.firstOrNull { it.beginMs >= now }
        next.visibility = if (event == null) View.GONE else View.VISIBLE
        if (event == null) return
        val value = "${whenText(event)} · ${event.title}"
        val line = activity.getString(R.string.k4cher_campo_next, value)
        next.text = SpannableString(line).apply {
            val at = line.indexOf(value)
            if (at >= 0) setSpan(StyleSpan(Typeface.ITALIC), at, at + value.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    // "09:00" today, "mañana 09:00", "lun 09:00"; the day alone when all-day.
    private fun whenText(event: CalendarCardSource.Event): String {
        val zone = ZoneId.systemDefault()
        val day = Instant.ofEpochMilli(event.beginMs).atZone(zone).toLocalDate()
        val today = LocalDate.now(zone)
        val dayName = when (day) {
            today -> null
            today.plusDays(1) -> activity.getString(R.string.k4cher_campo_tomorrow)
            else -> AppFormat.date(activity, event.beginMs, AppFormat.WEEKDAY).trimEnd('.')
        }
        val time = if (event.allDay) null else AppFormat.time(activity, event.beginMs)
        return listOfNotNull(dayName, time).joinToString(" ")
            .ifEmpty { activity.getString(R.string.k4cher_campo_today) }
    }

    // Read on every return home; the cool colour without usage access. Reading
    // today, in k4cher's readers or in reading apps, cools it back. The apps
    // are read here, as the uso screen reads them: the launcher's own list
    // may not be in yet on the first return after a start.
    fun refreshWarmth() {
        activity.lifecycleScope.launch {
            val fraction = withContext(Dispatchers.IO) {
                // k4cher: a focus or schedule running keeps the field at its calmest.
                val guard = com.supernova.launcher.k4cher.guard.GuardStore.get(activity).current()
                val blocked = com.supernova.launcher.k4cher.guard.GuardPolicy
                    .activeBlocks(guard, java.time.ZonedDateTime.now()).isNotEmpty()
                val focus = FocusStore.get(activity)
                val campo = CampoStore.get(activity)
                val ownReading = ReadingStore.get(activity).read().day.on(LocalDate.now())
                val packages = UsageReader.launchableApps(activity).keys
                val usage = if (blocked) null else UsageReader.todayMillisByPackage(activity, packages)
                usage?.let {
                    val reading = ownReading + CampoWarmth.readingAppMillis(it, campo::isReadingApp)
                    CampoWarmth.fraction(CampoWarmth.censoredMillis(it, focus::levelOf), reading)
                } ?: 0f
            }
            LockScreen.warmth = fraction
            field.animateTo(CampoWarmth.gradient(fraction), CampoWarmth.STOPS)
        }
    }

    private companion object {
        const val BLUR_DP = 6f
        const val CORNER_DP = 6f
    }
}
