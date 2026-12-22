package com.supernova.launcher

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

// Optional service: the only way for a third-party launcher to lock the
// screen on API 28+ without Device Admin. Nothing else depends on it, and
// gestures bound to lock fall back to prompting the user to enable it.
// k4cher: it also carries the system-wide guard (k4cher/guard), told of
// each window-state change.
class SupernovaAccessibilityService : AccessibilityService() {

    private var guard: com.supernova.launcher.k4cher.guard.GuardService? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // k4cher: a guard that fails to start leaves the service up.
        guard = runLogged("start the guard") { com.supernova.launcher.k4cher.guard.GuardService(this) }.getOrNull()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        guard?.stop()
        guard = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event != null) guard?.onEvent(event)
    }

    override fun onInterrupt() = Unit

    companion object {
        @Volatile
        private var instance: SupernovaAccessibilityService? = null

        // Switched on in the system's accessibility settings; the service
        // may not be connected yet even so.
        fun isEnabled(context: android.content.Context): Boolean {
            val flat = android.provider.Settings.Secure.getString(
                context.contentResolver,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            return flat.split(':').any {
                android.content.ComponentName.unflattenFromString(it)?.packageName == context.packageName
            }
        }

        // k4cher: connected right now, not only switched on, and its guard
        // started: one that failed to start guards nothing (GuardHealth).
        fun isRunning(): Boolean = instance?.guard != null

        fun lockScreen(): Boolean = perform(GLOBAL_ACTION_LOCK_SCREEN)

        fun showRecents(): Boolean = perform(GLOBAL_ACTION_RECENTS)

        fun showQuickSettings(): Boolean = perform(GLOBAL_ACTION_QUICK_SETTINGS)

        private fun perform(action: Int): Boolean {
            val service = instance ?: return false
            return service.performGlobalAction(action)
        }
    }
}
