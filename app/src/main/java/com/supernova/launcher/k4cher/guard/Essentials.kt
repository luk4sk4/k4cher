package com.supernova.launcher.k4cher.guard

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager

// k4cher: the apps the guard must never stand in front of, and the ones it
// looks after at all. Never trap the user: the phone and its emergency
// dialer, the default SMS app, Settings (where the service is switched
// off), the permission dialogs and k4cher itself always open, in focus too.
// Only apps with an entry in the app list are guarded, so a system screen
// that pops up from elsewhere (a sign-in sheet, an installer) never meets
// the gate. Read again at most once a minute: defaults and installs change.
class Essentials private constructor(private val context: Context) {

    private var readAt = 0L
    private var essential: Set<String> = emptySet()
    private var launchable: Set<String> = emptySet()
    private var keyboards: Set<String> = emptySet()
    private var homes: Set<String> = emptySet()

    fun isEssential(packageName: String): Boolean = packageName in fresh().essential

    fun isGuarded(packageName: String): Boolean = packageName in fresh().launchable && !isEssential(packageName)

    fun keyboards(): Set<String> = fresh().keyboards

    fun homes(): Set<String> = fresh().homes

    @Synchronized
    private fun fresh(): Essentials {
        val now = System.currentTimeMillis()
        if (now - readAt < REFRESH_MS && readAt != 0L) return this
        readAt = now
        val pm = context.packageManager
        keyboards = context.getSystemService(InputMethodManager::class.java)
            ?.inputMethodList?.mapTo(mutableSetOf()) { it.packageName }.orEmpty()
        homes = handlers(pm, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        launchable = inAppList(pm).mapTo(mutableSetOf()) { it.packageName }
        essential = KNOWN + context.packageName + keyboards + listOfNotNull(
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
            Telephony.Sms.getDefaultSmsPackage(context)
        ) + systemHandlers(pm, Intent(Intent.ACTION_DIAL)) + systemHandlers(pm, Intent(Settings.ACTION_SETTINGS)) +
            systemHandlers(pm, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        return this
    }

    // Only the system's own: any app may claim it can dial or show settings
    // (WhatsApp does), and that must not make it unblockable or keep it out
    // of the maleta. The user's chosen phone and SMS apps count by role.
    private fun systemHandlers(pm: PackageManager, intent: Intent): Set<String> =
        pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .filter { (it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
            .mapTo(mutableSetOf()) { it.activityInfo.packageName }

    private fun handlers(pm: PackageManager, intent: Intent): Set<String> =
        pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .mapTo(mutableSetOf()) { it.activityInfo.packageName }

    companion object {
        private const val REFRESH_MS = 60_000L

        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: Essentials? = null

        fun get(context: Context): Essentials = instance ?: synchronized(this) {
            instance ?: Essentials(context.applicationContext).also { instance = it }
        }

        // Every entry of the app list. Not MATCH_DEFAULT_ONLY: an icon needs
        // no DEFAULT category to be in the drawer, and an app without it was
        // timed but never closed, nor gated from outside the launcher.
        fun inAppList(pm: PackageManager): List<ActivityInfo> =
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo }

        // Calls, emergencies and the system's own dialogs, by their AOSP and
        // Google names.
        private val KNOWN = setOf(
            "com.android.phone", "com.android.server.telecom", "com.android.dialer", "com.google.android.dialer",
            "com.android.incallui", "com.android.emergency", "com.google.android.apps.safetyhub",
            "com.android.settings", "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.android.packageinstaller", "com.google.android.packageinstaller", "com.android.systemui", "android"
        )
    }
}
