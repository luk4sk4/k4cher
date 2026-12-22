package com.supernova.launcher.k4cher.notify

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.supernova.launcher.k4cher.CensorLevel
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.extras.ExtrasStore
import com.supernova.launcher.k4cher.guard.Essentials
import com.supernova.launcher.runLogged
import java.lang.ref.WeakReference
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// k4cher: its side of Supernova's notification listener. With deliveries
// on, a censored app's notification is snoozed until the next delivery
// time (Batching has the rules); the sheet and INICIO read what waits. The
// listener calls in on connect, disconnect and every post or removal.
object NotificationBatcher {

    private var service: WeakReference<NotificationListenerService>? = null
    private val changed = MutableStateFlow(0)

    // Ticks on every change, for the sheet and INICIO to read again.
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
        val extras = ExtrasStore.get(listener).current()
        if (!extras.deliveriesOn) return
        val note = Batching.Incoming(
            sbn.packageName,
            FocusStore.get(listener).levelOf(sbn.packageName),
            isOngoing(sbn),
            sbn.notification.category,
            Essentials.get(listener).isEssential(sbn.packageName)
        )
        val now = LocalDateTime.now()
        if (Batching.holds(note, listener.packageName, now, extras.deliveries)) {
            listener.snoozeNotification(sbn.key, Batching.millisUntilNext(now, extras.deliveries))
        }
    }

    private fun isOngoing(sbn: StatusBarNotification): Boolean =
        sbn.isOngoing || (sbn.notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0

    // The packages of what waits for the next delivery, one per
    // notification: what the system keeps snoozed for censored apps (a
    // snooze the user made from the shade on a free app isn't k4cher's),
    // without group summaries. Empty while the listener is off.
    fun heldPackages(): List<String> =
        held(withSummaries = false).map { it.packageName }

    // Deliveries switched off: everything held comes back at once. A
    // listener can't cancel a snooze, so each is snoozed again for an
    // instant, summaries included.
    fun releaseHeld() {
        val listener = service?.get() ?: return
        held(withSummaries = true).forEach {
            runLogged("release held notification") { listener.snoozeNotification(it.key, RELEASE_MS) }
        }
        changed.value++
    }

    private fun held(withSummaries: Boolean): List<StatusBarNotification> {
        val listener = service?.get() ?: return emptyList()
        val levels = FocusStore.get(listener)
        return runCatching { listener.snoozedNotifications }.getOrNull().orEmpty()
            .filter { withSummaries || (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
            .filter { levels.levelOf(it.packageName) == CensorLevel.CENSORED }
    }

    private const val RELEASE_MS = 1L
}
