package com.supernova.launcher.k4cher.notify

import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.extras.ExtraSheet
import com.supernova.launcher.k4cher.extras.ExtrasStore
import com.supernova.launcher.k4cher.guard.GateIntents
import com.supernova.launcher.ui.PermissionPrompts
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.launch

// k4cher: the deliveries' sheet, from the widgets page or INICIO's held
// line. Hold or not; the times, each changed on CAMPO's dark clock or
// taken away (the last one stays), and one more to add; then what waits
// now, as apps and how many, never what they say. Without notification
// access, the way to give it.
class DeliverySheet(private val activity: FragmentActivity, private val onClosed: () -> Unit = {}) {

    private val store = ExtrasStore.get(activity)

    fun open() {
        val sheet = ExtraSheet(activity, R.string.k4cher_deliveries_title, R.string.k4cher_deliveries_body, onClosed)
        val hold = sheet.row {
            store.update { it.copy(deliveriesOn = !it.deliveriesOn) }
            // Off: what was held comes now, not at the next time.
            if (!store.current().deliveriesOn) NotificationBatcher.releaseHeld()
        }
        val times = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        sheet.rows.addView(times)
        sheet.row { pick(null) { sheet.render() } }.setText(R.string.k4cher_deliveries_add)
        sheet.render = {
            val extras = store.current()
            hold.setText(
                if (extras.deliveriesOn) R.string.k4cher_deliveries_hold_on else R.string.k4cher_deliveries_hold_off
            )
            showTimes(times, extras.deliveries) { sheet.render() }
            showHeld(sheet, extras.deliveries, extras.deliveriesOn)
        }
        // What waits changes as notifications come and go.
        val watch = activity.lifecycleScope.launch { NotificationBatcher.changes.collect { sheet.render() } }
        sheet.onDismiss = { watch.cancel() }
        sheet.show()
    }

    private fun showTimes(list: LinearLayout, times: List<LocalTime>, changed: () -> Unit) {
        list.removeAllViews()
        val inflater = LayoutInflater.from(activity)
        times.forEach { time ->
            val row = inflater.inflate(R.layout.view_k4cher_delivery_time, list, false)
            row.findViewById<TextView>(R.id.deliveryTime).apply {
                text = CampoDates.time(activity, time)
                setOnClickListener { pick(time, changed) }
            }
            row.findViewById<TextView>(R.id.deliveryRemove).apply {
                visibility = if (times.size > 1) View.VISIBLE else View.INVISIBLE
                setOnClickListener {
                    store.update { it.copy(deliveries = Batching.without(it.deliveries, time)) }
                    changed()
                }
            }
            list.addView(row)
        }
    }

    private fun showHeld(sheet: ExtraSheet, times: List<LocalTime>, on: Boolean) {
        val next = CampoDates.time(activity, Batching.nextDelivery(LocalDateTime.now(), times).toLocalTime())
        if (!NotificationBatcher.connected) {
            sheet.note(R.string.k4cher_deliveries_now, null, R.string.k4cher_deliveries_no_access) {
                PermissionPrompts.openNotificationAccessWithHelp(activity)
            }
            return
        }
        val held = Batching.tally(NotificationBatcher.heldPackages())
        val total = held.sumOf { it.second }
        val head = if (total == 0) {
            // Off, nothing is held and nothing waits for a time.
            if (on) {
                activity.getString(R.string.k4cher_deliveries_none, next)
            } else {
                activity.getString(R.string.k4cher_deliveries_off_now)
            }
        } else {
            activity.getString(R.string.k4cher_deliveries_held, AppFormat.number(activity, total), next)
        }
        val apps = held.map { (pkg, count) ->
            "${GateIntents.label(activity, pkg)} · ${AppFormat.number(activity, count)}"
        }
        sheet.note(R.string.k4cher_deliveries_now, (listOf(head) + apps).joinToString("\n"))
    }

    // [old] null adds a time; otherwise it is changed.
    private fun pick(old: LocalTime?, changed: () -> Unit) {
        val start = old ?: LocalTime.of(DEFAULT_HOUR, 0)
        val picker = MaterialTimePicker.Builder()
            .setTheme(R.style.ThemeOverlay_Campo_TimePicker)
            .setTimeFormat(if (DateFormat.is24HourFormat(activity)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
            .setHour(start.hour)
            .setMinute(start.minute)
            .build()
        picker.addOnPositiveButtonClickListener {
            val time = LocalTime.of(picker.hour, picker.minute)
            store.update { it.copy(deliveries = Batching.withTime(it.deliveries, old, time)) }
            changed()
        }
        picker.show(activity.supportFragmentManager, PICKER_TAG)
    }

    private companion object {
        const val DEFAULT_HOUR = 21
        const val PICKER_TAG = "k4cher.deliveries.time"
    }
}
