package com.supernova.launcher.k4cher.campo.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

// k4cher CAMPO: calendario, two pages left of INICIO. The week ahead to
// pick a day from, that day as a field of hours with its events placed by
// time and the now line on today, and a line for each of the next days.
// Read while the launcher is in front and again on every calendar change.
// Must be built before the activity starts: it registers for the
// permission's answer.
internal class CalendarPage(private val activity: FragmentActivity, val view: View) {

    private val query = CalendarQuery(activity)
    private val views = CalendarViews(activity, view, onPick = ::select, onEvent = ::openEvent)
    private var today = LocalDate.now()
    private var selected = today
    private var job: Job? = null
    private var watching = false
    private var deniedForGood = false
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = load()
    }
    private val ask = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        deniedForGood = !granted && !activity.shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)
        load()
    }

    init {
        view.findViewById<View>(R.id.campoCalAdd).setOnClickListener { addEvent() }
        view.findViewById<View>(R.id.campoCalAllow).setOnClickListener { askPermission() }
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                // A new day since: back to it.
                if (LocalDate.now() != today) {
                    today = LocalDate.now()
                    selected = today
                }
                load()
            }

            override fun onStop(owner: LifecycleOwner) = unwatch()
        })
    }

    private fun select(day: LocalDate) {
        selected = day
        load()
    }

    private fun load() {
        if (!query.granted()) {
            views.showPermission(true)
            return
        }
        views.showPermission(false)
        watch()
        val day = selected
        val now = today
        job?.cancel()
        job = activity.lifecycleScope.launch {
            val model = withContext(Dispatchers.IO) { read(day, now) }
            views.render(model)
        }
    }

    private fun read(day: LocalDate, now: LocalDate): CalendarDay {
        val zone = ZoneId.systemDefault()
        val week = DayLayout.strip(now)
        val from = minOf(week.first(), day)
        val until = maxOf(week.last(), day, now.plusDays(NEXT_DAYS.toLong())).plusDays(1)
        val events = query.read(from, until, zone)
        val onDay = DayLayout.on(events, day, zone)
        return CalendarDay(
            selected = day,
            today = now,
            week = week.map { it to DayLayout.on(events, it, zone).isNotEmpty() },
            allDay = onDay.filter { it.allDay },
            timed = onDay.filterNot { it.allDay }.map { it to DayLayout.span(it, day, zone) },
            next = (1..NEXT_DAYS).map { now.plusDays(it.toLong()) }.map { it to DayLayout.on(events, it, zone) }
        )
    }

    private fun watch() {
        if (watching) return
        watching = runCatching {
            activity.contentResolver.registerContentObserver(CalendarContract.Instances.CONTENT_URI, true, observer)
        }.isSuccess
    }

    private fun unwatch() {
        if (!watching) return
        watching = false
        runCatching { activity.contentResolver.unregisterContentObserver(observer) }
    }

    // Asked again until the phone stops showing the question; then its
    // settings page, where the permission can still be given.
    private fun askPermission() {
        if (deniedForGood) {
            start(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", activity.packageName, null))
            )
        } else {
            ask.launch(Manifest.permission.READ_CALENDAR)
        }
    }

    // The calendar app's new event, at the next hour on the chosen day.
    private fun addEvent() {
        val hour = if (selected == today) LocalTime.now().hour + 1 else DEFAULT_HOUR
        val begin = CampoDates.millis(selected, LocalTime.of(hour.coerceAtMost(LAST_HOUR), 0))
        start(
            Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + HOUR_MS)
        )
    }

    private fun openEvent(event: DayEvent) {
        start(
            Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id))
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.beginMs)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.endMs)
        )
    }

    private fun start(intent: Intent) {
        val started = runCatching { activity.startActivity(intent) }.isSuccess
        if (!started) Toast.makeText(activity, R.string.k4cher_campo_no_calendar_app, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val NEXT_DAYS = 4
        const val DEFAULT_HOUR = 9
        const val LAST_HOUR = 23
        const val HOUR_MS = 60L * 60 * 1000
    }
}
