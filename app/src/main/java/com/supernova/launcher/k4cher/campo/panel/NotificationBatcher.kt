package com.supernova.launcher.k4cher.campo.panel

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.campo.CampoStore
import com.supernova.launcher.runLogged
import java.lang.ref.WeakReference
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// k4cher CAMPO: its side of Supernova's notification listener. It holds a
// censored app's notification back until the next delivery time when the
// panel's "retener" is on (Batching has the rules), and gives the panel
// what is showing and what is waiting. The listener calls in on connect,
// disconnect and every post or removal.
object NotificationBatcher {

    private var service: WeakReference<NotificationListenerService>? = null
    private val changed = MutableStateFlow(0)

    // Ticks on every change, for the panel to read again.
    val changes: StateFlow<Int> = changed

    val connected: Boolean get() = service?.get() != null

    fun attach(listener: NotificationListenerService) {
        service = WeakReference(listener)
        changed.value++
    }

    fun detach() {
        service = null
        changed.value++
    }

    fun onPosted(listener: NotificationListenerService, sbn: StatusBarNotification?) {
        if (sbn != null) runLogged("hold notification") { holdIfDue(listener, sbn) }
        changed.value++
    }

    fun onRemoved() {
        changed.value++
    }

    private fun holdIfDue(listener: NotificationListenerService, sbn: StatusBarNotification) {
        val settings = CampoStore.get(listener).snapshot.value ?: return
        if (!settings.holdCensored) return
        val note = Batching.Incoming(
            sbn.packageName,
            FocusStore.get(listener).levelOf(sbn.packageName),
            isOngoing(sbn),
            sbn.notification.category
        )
        val now = LocalDateTime.now()
        if (Batching.holds(note, listener.packageName, now, settings.deliveries)) {
            listener.snoozeNotification(sbn.key, Batching.millisUntilNext(now, settings.deliveries))
        }
    }

    fun isOngoing(sbn: StatusBarNotification): Boolean =
        sbn.isOngoing || (sbn.notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0

    // What the panel lists: clearable or not, newest first, without group
    // summaries or ongoing ones.
    fun active(): List<StatusBarNotification> {
        val listener = service?.get() ?: return emptyList()
        val all = runCatching { listener.activeNotifications }.getOrNull().orEmpty()
        return all.filter { sbn ->
            !isOngoing(sbn) && (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
        }.sortedByDescending { it.postTime }
    }

    // What is waiting for the next delivery.
    fun held(): List<StatusBarNotification> {
        val listener = service?.get() ?: return emptyList()
        return runCatching { listener.snoozedNotifications }.getOrNull().orEmpty().toList()
    }

    fun cancel(key: String) {
        runLogged("dismiss notification") { service?.get()?.cancelNotification(key) }
    }
}
