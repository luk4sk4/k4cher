package com.supernova.launcher.k4cher.guard

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.session.MediaSessionManager
import android.os.Handler
import android.os.Looper
import com.supernova.launcher.notification.SupernovaNotificationListener
import com.supernova.launcher.runLogged

// k4cher: a session's time is up, so its app is closed: what it plays is
// paused, home takes its place and the end card stands over home, not over
// the app. Android lets no app end another's process (since 14 not even in
// the background), so the app stays in recents, stopped, and opening it
// from there meets the rest or the gate.
object SessionEnd {

    private const val CHECK_MS = 1_500L
    private const val HOME_MS = 700L
    private val handler = Handler(Looper.getMainLooper())

    fun close(service: AccessibilityService, packageName: String) {
        pause(service, packageName)
        // No user action: the app is not told the user left it, which is
        // its cue to carry on in a picture-in-picture window.
        val home = GateIntents.homeIntent().addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        val card = GateIntents.card(service, packageName, end = true)
        runLogged("close an app at its session's end") { service.startActivities(arrayOf(home, card)) }
        handler.postDelayed({ insist(service, packageName, card) }, CHECK_MS)
    }

    // Some phones drop, without an error, a screen started from the
    // background. The home button's own action is never dropped, and with
    // home in front the card may start.
    private fun insist(service: AccessibilityService, packageName: String, card: Intent) {
        runLogged("insist on closing an app") {
            if (FrontApp.left(service, packageName)) return
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            handler.postDelayed({ runLogged("the end card, again") { service.startActivity(card) } }, HOME_MS)
        }
    }

    // "alargar": the app comes back where it was left.
    fun reopen(context: Context, packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        runLogged("reopen an extended app") { context.startActivity(intent) }
    }

    // Needs notification access, as the music strip does; without it the
    // app is left all the same.
    fun pause(context: Context, packageName: String) {
        if (!SupernovaNotificationListener.isEnabled(context)) return
        runLogged("pause an app at its session's end") {
            context.getSystemService(MediaSessionManager::class.java)
                ?.getActiveSessions(ComponentName(context, SupernovaNotificationListener::class.java))
                ?.filter { it.packageName == packageName }
                ?.forEach { it.transportControls.pause() }
        }
    }
}
