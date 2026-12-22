package com.supernova.launcher.k4cher.guard

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.session.MediaSessionManager
import com.supernova.launcher.notification.SupernovaNotificationListener
import com.supernova.launcher.runLogged

// k4cher: a session's time is up, so its app is closed: what it plays is
// paused, home takes its place and the end card stands over home, not over
// the app. Android lets no app end another's process (since 14 not even in
// the background), so the app stays in recents, stopped, and opening it
// from there meets the rest or the gate.
object SessionEnd {

    fun close(service: AccessibilityService, packageName: String) {
        pause(service, packageName)
        // No user action: the app is not told the user left it, which is
        // its cue to carry on in a picture-in-picture window.
        val home = GateIntents.homeIntent().addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        val card = GateIntents.card(service, packageName, end = true)
        runLogged("close an app at its session's end") { service.startActivities(arrayOf(home, card)) }
            .onFailure { service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) }
    }

    // "alargar": the app comes back where it was left.
    fun reopen(context: Context, packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        runLogged("reopen an extended app") { context.startActivity(intent) }
    }

    // Needs notification access, as the music strip does; without it the
    // app is left all the same.
    private fun pause(context: Context, packageName: String) {
        if (!SupernovaNotificationListener.isEnabled(context)) return
        runLogged("pause an app at its session's end") {
            context.getSystemService(MediaSessionManager::class.java)
                ?.getActiveSessions(ComponentName(context, SupernovaNotificationListener::class.java))
                ?.filter { it.packageName == packageName }
                ?.forEach { it.transportControls.pause() }
        }
    }
}
