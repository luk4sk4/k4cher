package com.supernova.launcher.k4cher.campo.panel

import android.app.Activity
import android.app.Notification
import android.content.Intent
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.campo.CampoStore
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.notification.SupernovaNotificationListener
import com.supernova.launcher.runLogged
import com.supernova.launcher.ui.PendingStarts
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

// k4cher CAMPO panel: the notifications. Those let through, newest first
// (tap opens one and closes the panel, a sideways swipe clears it); the
// ones held for the next delivery as one calm block of app names and
// counts, never a "deliver now"; and the switch that holds censored apps'
// notifications. Without notification access, a word and the way to it.
internal class PanelNotifications(
    private val activity: Activity,
    root: View,
    private val onOpened: () -> Unit
) {
    private val store = CampoStore.get(activity)
    private val list: LinearLayout = root.findViewById(R.id.campoPanelNotes)
    private val empty: TextView = root.findViewById(R.id.campoPanelNotesEmpty)
    private val access: View = root.findViewById(R.id.campoPanelAccess)
    private val held: View = root.findViewById(R.id.campoPanelHeld)
    private val heldTitle: TextView = root.findViewById(R.id.campoPanelHeldTitle)
    private val heldApps: TextView = root.findViewById(R.id.campoPanelHeldApps)
    private val hold: TextView = root.findViewById(R.id.campoPanelHold)

    init {
        FieldDrawable.paint(held, R.color.campo_held_field)
        access.setOnClickListener {
            runLogged("notification access") {
                activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }
        hold.setOnClickListener {
            store.setHoldCensored(!(store.snapshot.value?.holdCensored ?: false))
        }
    }

    fun render() {
        val settings = store.snapshot.value
        val holding = settings?.holdCensored == true
        hold.text = activity.getString(
            R.string.k4cher_panel_hold,
            activity.getString(if (holding) R.string.k4cher_panel_hold_on else R.string.k4cher_panel_hold_off)
        )
        val allowed = SupernovaNotificationListener.isEnabled(activity)
        access.visibility = if (allowed) View.GONE else View.VISIBLE
        val notes = if (allowed) NotificationBatcher.active() else emptyList()
        list.removeAllViews()
        notes.forEach { list.addView(row(it)) }
        empty.visibility = if (notes.isEmpty()) View.VISIBLE else View.GONE
        empty.setText(if (allowed) R.string.k4cher_panel_no_notifications else R.string.k4cher_panel_no_access)
        renderHeld(if (allowed) NotificationBatcher.held() else emptyList(), settings)
    }

    private fun renderHeld(waiting: List<StatusBarNotification>, settings: CampoStore.Snapshot?) {
        held.visibility = if (waiting.isEmpty()) View.GONE else View.VISIBLE
        if (waiting.isEmpty()) return
        val next = Batching.nextDelivery(LocalDateTime.now(), settings?.deliveries ?: Batching.DEFAULT_TIMES)
        heldTitle.text = activity.getString(
            R.string.k4cher_panel_held,
            AppFormat.number(activity, waiting.size),
            CampoDates.time(activity, next.toLocalTime())
        )
        heldApps.text = waiting.groupingBy { it.packageName }.eachCount().entries
            .sortedByDescending { it.value }
            .joinToString(SEPARATOR) { "${appName(it.key)} ${AppFormat.number(activity, it.value)}" }
    }

    private fun row(sbn: StatusBarNotification): View {
        val view = LayoutInflater.from(activity).inflate(R.layout.view_campo_panel_note, list, false)
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)
        view.findViewById<TextView>(R.id.campoNoteTitle).text = title ?: appName(sbn.packageName)
        view.findViewById<TextView>(R.id.campoNoteText).apply {
            this.text = text
            visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        val time = Instant.ofEpochMilli(sbn.postTime).atZone(ZoneId.systemDefault()).toLocalTime()
        view.findViewById<TextView>(R.id.campoNoteApp).text =
            activity.getString(
                R.string.k4cher_panel_note_app, appName(sbn.packageName), CampoDates.time(activity, time)
            )
        view.findViewById<ImageView>(R.id.campoNoteIcon).setImageDrawable(
            // Icon reads another app's resources by itself: no package context.
            sbn.notification.smallIcon?.loadDrawable(activity)?.mutate()?.apply {
                setTint(activity.getColor(R.color.campo_ink))
            }
        )
        view.setOnClickListener { open(sbn) }
        if (sbn.isClearable) view.setOnTouchListener(SwipeAway(view) { NotificationBatcher.cancel(sbn.key) })
        return view
    }

    private fun open(sbn: StatusBarNotification) {
        val intent = sbn.notification.contentIntent ?: return
        runLogged("open notification") { PendingStarts.send(intent) }
        if ((sbn.notification.flags and Notification.FLAG_AUTO_CANCEL) != 0) NotificationBatcher.cancel(sbn.key)
        onOpened()
    }

    // Asked twice a row on every render: kept, one package manager call
    // per app instead.
    private val names = HashMap<String, String>()

    @Suppress("DEPRECATION")
    private fun appName(packageName: String): String = names.getOrPut(packageName) {
        runCatching {
            val pm = activity.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }

    private companion object {
        const val SEPARATOR = " · "
    }
}
