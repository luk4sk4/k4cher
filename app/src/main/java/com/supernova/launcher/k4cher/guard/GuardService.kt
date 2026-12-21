package com.supernova.launcher.k4cher.guard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import com.supernova.launcher.k4cher.FocusStore
import java.time.ZonedDateTime

// k4cher: the guard inside the accessibility service. Each window-state
// event names the app in front (Defang's way: no window content read, only
// the event's package); after a short settle it asks GuardPolicy what
// stands in front of that app, wherever it came from (a notification,
// recents, a link), and puts up the gate, a focus card or the end of a
// session over it. While an app's session runs, a small overlay shows the
// time left; a tick keeps watching so a session that ends, or a schedule
// that starts, with the app in front is caught there.
class GuardService(private val service: AccessibilityService) {

    private val essentials = Essentials.get(service)
    private val store = GuardStore.get(service)
    private val levels = FocusStore.get(service)
    private val handler = Handler(Looper.getMainLooper())
    private val overlay = SessionOverlay(service)
    private val check = Runnable { check() }

    // The user's app in front, or null for a launcher or k4cher's own screens.
    private var foreground: String? = null

    // The app whose session time is showing: its end, in front, is the end card.
    private var timing: String? = null
    private var lastShown: String? = null
    private var lastShownMs = 0L

    fun onEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString().orEmpty()
        val kind = Foreground.classify(
            pkg, event.className?.toString(), service.packageName, essentials.keyboards(), essentials.homes()
        )
        when (kind) {
            Foreground.Kind.IGNORE -> Unit
            Foreground.Kind.NONE -> {
                foreground = null
                timing = null
                overlay.hide()
                handler.removeCallbacks(check)
            }
            Foreground.Kind.APP -> {
                if (pkg != foreground) timing = null
                foreground = pkg
                handler.removeCallbacks(check)
                handler.postDelayed(check, SETTLE_MS)
            }
        }
    }

    fun stop() {
        handler.removeCallbacks(check)
        overlay.hide()
    }

    private fun check() {
        handler.removeCallbacks(check)
        val pkg = foreground ?: return
        store.settle()
        val verdict = if (essentials.isGuarded(pkg)) {
            GuardPolicy.decide(pkg, levels.levelOf(pkg), false, store.current(), ZonedDateTime.now())
        } else {
            Verdict.Allow
        }
        val inSession = GuardPolicy.inSession(store.current(), pkg, System.currentTimeMillis())
        when {
            verdict == Verdict.Allow && inSession -> showTime(pkg)
            verdict == Verdict.Allow -> overlay.hide()
            timing == pkg -> cover(pkg, GateIntents.card(service, pkg, end = true))
            verdict is Verdict.Blocked -> cover(pkg, GateIntents.card(service, pkg, end = false))
            else -> cover(pkg, GateIntents.gateOver(service, pkg, (verdict as? Verdict.Cooldown)?.untilMs))
        }
        handler.postDelayed(check, if (timing != null) TICK_MS else IDLE_TICK_MS)
    }

    private fun showTime(pkg: String) {
        timing = pkg
        overlay.show(store.current().sessions[pkg] ?: return)
    }

    private fun cover(pkg: String, intent: Intent) {
        timing = null
        overlay.hide()
        val now = System.currentTimeMillis()
        if (GuardCover.showing || !Foreground.shouldShow(pkg, lastShown, lastShownMs, now, REPEAT_MS)) return
        lastShown = pkg
        lastShownMs = now
        runCatching { service.startActivity(intent) }
    }

    private companion object {
        const val SETTLE_MS = 250L
        const val TICK_MS = 1_000L
        const val IDLE_TICK_MS = 5_000L
        const val REPEAT_MS = 2_000L
    }
}

// Whether one of the guard's screens (a gate over an app, a card) is up,
// so the app under it firing events doesn't put up a second one.
object GuardCover {
    @Volatile
    var showing: Boolean = false
}
