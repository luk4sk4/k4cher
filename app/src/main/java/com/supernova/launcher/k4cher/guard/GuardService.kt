package com.supernova.launcher.k4cher.guard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import com.supernova.launcher.k4cher.CensorLevel
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.extras.Grayscale
import com.supernova.launcher.k4cher.extras.K4cherAdmin
import com.supernova.launcher.k4cher.extras.Protection
import com.supernova.launcher.runLogged
import java.time.ZonedDateTime

// k4cher: the guard inside the accessibility service. Each window-state
// event names the app in front (Defang's way: no window content read, only
// the event's package); after a short settle it asks GuardPolicy what
// stands in front of that app, wherever it came from (a notification,
// recents, a link), and puts up the gate or a focus card over it, or
// closes it at the end of its session (SessionEnd). While an app's session runs, a small overlay shows the
// time left; a tick keeps watching so a session that ends, or a schedule
// that starts, with the app in front is caught there. The same signal
// turns the extras' grey on and off (Grayscale), and during a focus or a
// schedule keeps Settings' device admin screens closed while uninstall
// protection is on (Protection).
// Nothing here may throw out to the system: an accessibility service that
// crashes is marked as such and stays off until the user switches it on
// again by hand, so every way in (an event, the tick, stopping) catches
// and logs its failures (runLogged) and the guard carries on.
class GuardService(private val service: AccessibilityService) {

    private val essentials = Essentials.get(service)
    private val store = GuardStore.get(service)
    private val levels = FocusStore.get(service)
    private val handler = Handler(Looper.getMainLooper())
    private val overlay = SessionOverlay(service)
    private val check = Runnable { runLogged("guard check") { check() }.onFailure { retry() } }
    private val gray = Grayscale.get(service)
    private val screens = ScreenNames(service)
    private val away = SessionAway(service)

    // The user's app in front, or null for a launcher or k4cher's own screens.
    private var foreground: String? = null
    private var foregroundClass: String? = null

    // An app one of whose windows, but none of its screens, says it is in front.
    private var unsure = ""
    private val settle = Runnable {
        runLogged("tell the app in front") {
            val front = FrontApp.behind(service, unsure, foreground)
            val home = front != unsure && (front == service.packageName || front in essentials.homes())
            if (front == null || home) left() else take(front)
        }
    }

    // The app whose session time is showing: its end, in front, is the end card.
    private var timing: String? = null
    private var lastShown: String? = null
    private var lastShownMs = 0L

    init {
        runLogged("start the guard") {
            // A grey left on by a process that died is given back first.
            gray.release()
            GuardSetup.returnAfterSwitchOn(service)
            FrontApp.atStart(service)?.takeIf(essentials::isGuarded)?.let(::take)
        }
    }

    fun onEvent(event: AccessibilityEvent) {
        runLogged("guard event") { follow(event) }
    }

    fun stop() {
        handler.removeCallbacks(settle)
        handler.removeCallbacks(check)
        runLogged("stop the guard") {
            away.stop()
            overlay.hide()
            gray.release()
        }
    }

    private fun follow(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString().orEmpty()
        val className = event.className?.toString()
        val screen = screens.current(pkg, className)
        // Settings is a home too (its FallbackHome): its device admin
        // screens still count as an app in front, for Protection.
        val kind = if (Protection.isAdminScreen(screen)) {
            Foreground.Kind.APP
        } else {
            Foreground.classify(pkg, className, service.packageName, essentials.keyboards(), essentials.homes())
        }
        when (kind) {
            Foreground.Kind.IGNORE -> Unit
            Foreground.Kind.NONE -> left()
            Foreground.Kind.APP -> {
                handler.removeCallbacks(settle)
                if (pkg == foreground || className != null && screens.isActivity(pkg, className)) {
                    take(pkg)
                } else {
                    // Not one of its screens: back from recents, or only a
                    // panel over another app. Asked once things settle.
                    unsure = pkg
                    handler.postDelayed(settle, SETTLE_MS)
                }
            }
        }
    }

    // [pkg] is the app in front.
    private fun take(pkg: String) {
        if (pkg != foreground) {
            timing = null
            foreground?.let(away::watch)
            away.back(pkg)
        }
        foreground = pkg
        foregroundClass = screens.current(pkg, null)
        gray.follow(pkg)
        handler.removeCallbacks(check)
        handler.postDelayed(check, SETTLE_MS)
    }

    // No app of the user's in front: nothing to time, grey or watch.
    private fun left() {
        foreground?.let(away::watch)
        foreground = null
        timing = null
        handler.removeCallbacks(settle)
        handler.removeCallbacks(check)
        overlay.hide()
        gray.follow(null)
    }

    // A check that failed keeps watching, a little later.
    private fun retry() {
        handler.removeCallbacks(check)
        handler.postDelayed(check, IDLE_TICK_MS)
    }

    private fun check() {
        handler.removeCallbacks(check)
        // Not only what the last event said: a late one from the app being
        // left would keep it "in front" for good (FrontApp).
        val pkg = foreground?.takeUnless { FrontApp.left(service, it) } ?: return left()
        store.settle()
        if (keepsAdminClosed()) {
            cover(pkg, GateIntents.card(service, pkg, end = false, protect = true))
            handler.postDelayed(check, IDLE_TICK_MS)
            return
        }
        val verdict = if (essentials.isGuarded(pkg)) {
            GuardPolicy.decide(pkg, levels.levelOf(pkg), false, store.current(), ZonedDateTime.now())
        } else {
            Verdict.Allow
        }
        // A free app's time isn't counted, nor what was left of a session
        // from before it was set free.
        val sessionEnd = store.current().sessions[pkg]
            ?.takeIf { it > System.currentTimeMillis() && levels.levelOf(pkg) != CensorLevel.FREE }
        // Its level may have changed with it in front.
        gray.follow(pkg)
        when {
            verdict == Verdict.Allow && sessionEnd != null -> {
                timing = pkg
                overlay.show(sessionEnd)
            }
            verdict == Verdict.Allow -> overlay.hide()
            timing == pkg -> endSession(pkg)
            verdict is Verdict.Blocked -> cover(pkg, GateIntents.card(service, pkg, end = false))
            else -> cover(pkg, GateIntents.gateOver(service, pkg, (verdict as? Verdict.Cooldown)?.untilMs))
        }
        handler.postDelayed(check, if (timing != null) TICK_MS else IDLE_TICK_MS)
    }

    // Settings' device admin screens, during a focus or a schedule, while
    // k4cher is the admin that keeps itself from being uninstalled.
    private fun keepsAdminClosed(): Boolean =
        Protection.isAdminScreen(foregroundClass) && Protection.keepsClosed(
            K4cherAdmin.isActive(service),
            GuardPolicy.activeBlocks(store.current(), ZonedDateTime.now()).isNotEmpty(),
            foregroundClass
        )

    // The time chosen is up with the app in front: it is closed, always.
    private fun endSession(pkg: String) {
        timing = null
        overlay.hide()
        lastShown = pkg
        lastShownMs = System.currentTimeMillis()
        SessionEnd.close(service, pkg)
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
