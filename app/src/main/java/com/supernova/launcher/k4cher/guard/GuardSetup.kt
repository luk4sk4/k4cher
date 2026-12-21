package com.supernova.launcher.k4cher.guard

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import com.supernova.launcher.R
import com.supernova.launcher.SupernovaAccessibilityService
import com.supernova.launcher.databinding.ActivityK4cherFocusBinding

// k4cher: turning the guard on, after Defang's AccessibilityServiceHelper.
// The state in one line; while it's off, why it's needed and the way to
// the accessibility settings, scrolled to k4cher's row where the phone
// honours it. On Android 13 and later a sideloaded app's service starts
// greyed out ("restricted setting"): the steps to allow it are shown with
// a way to the app's info. Last, the battery: some phones stop background
// services, so k4cher asks once to be left out of battery optimisation.
// Every system screen opens only on a tap, inside foco's own task, and
// once the switch is on foco comes back over it (the service tells it),
// which clears Settings from that task: left behind on its own, Settings
// stayed in recents and came back by itself when the launcher was updated
// (the system resumes the top task while the home is away).
class GuardSetup(private val context: Context, private val binding: ActivityK4cherFocusBinding) {

    init {
        binding.focusSetupOpen.setOnClickListener {
            askedAtMs = SystemClock.elapsedRealtime()
            openAccessibility(context)
        }
        binding.focusSetupAppInfo.setOnClickListener { openAppInfo() }
        binding.focusSetupBatteryOpen.setOnClickListener { askBattery() }
    }

    // On every return to the screen: the user may have just switched it on.
    fun render() {
        val stopped = GuardHealth.stopped(context)
        val on = SupernovaAccessibilityService.isEnabled(context) && !stopped
        val restricted = !on && !stopped && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val battery = !ignoringBattery()
        binding.focusSetupState.setText(
            when {
                stopped -> R.string.k4cher_guard_entry_stopped
                on -> R.string.k4cher_guard_entry_on
                else -> R.string.k4cher_guard_entry_off
            }
        )
        binding.focusSetupWhy.setText(
            if (stopped) R.string.k4cher_guard_setup_stopped else R.string.k4cher_guard_setup_why
        )
        listOf(binding.focusSetupWhy, binding.focusSetupOpen).forEach { it.visibility = visible(!on) }
        listOf(binding.focusSetupRestricted, binding.focusSetupAppInfo).forEach { it.visibility = visible(restricted) }
        listOf(binding.focusSetupBattery, binding.focusSetupBatteryOpen).forEach { it.visibility = visible(battery) }
    }

    private fun visible(shown: Boolean) = if (shown) View.VISIBLE else View.GONE

    private fun ignoringBattery(): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) != false

    private fun openAppInfo() {
        start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ownPackage()))
    }

    private fun ownPackage(): Uri = Uri.fromParts("package", context.packageName, null)

    // The system's own dialog, asked once and explained above it; Defang
    // asks the same, as a service that must keep running.
    @SuppressLint("BatteryLife")
    private fun askBattery() {
        val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, ownPackage())
        if (!start(ask)) start(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    private fun start(intent: Intent): Boolean =
        runCatching { context.startActivity(inTask(context, intent)) }.isSuccess

    companion object {
        private const val ARGS_KEY = ":settings:fragment_args_key"
        private const val RETURN_WINDOW_MS = 10 * 60_000L

        // When "activar en accesibilidad" was tapped, in this process.
        @Volatile
        private var askedAtMs = 0L

        // From the service as it connects: foco again, fresh, if the user
        // went to switch it on from there a moment ago. Once.
        fun returnAfterSwitchOn(context: Context) {
            val asked = askedAtMs
            askedAtMs = 0L
            if (asked != 0L && SystemClock.elapsedRealtime() - asked < RETURN_WINDOW_MS) FocusActivity.open(context)
        }

        // The accessibility settings, scrolled to and lighting up k4cher's
        // row: undocumented extras AOSP and most skins honour, ignored
        // elsewhere.
        fun openAccessibility(context: Context) {
            val flat = ComponentName(context, SupernovaAccessibilityService::class.java).flattenToString()
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .putExtra(ARGS_KEY, flat)
                .putExtra(":settings:show_fragment_args", Bundle().apply { putString(ARGS_KEY, flat) })
            runCatching { context.startActivity(inTask(context, intent)) }
        }

        // From a screen, into its task: gone with it, never a stray task.
        // From elsewhere a new task is the only way.
        fun inTask(context: Context, intent: Intent): Intent =
            if (context is android.app.Activity) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
