package com.supernova.launcher.k4cher.extras

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.guard.Essentials
import com.supernova.launcher.runLogged

// k4cher: the system's grey, switched as the guard sees apps come and go
// (GrayRules decides). Writing secure settings takes WRITE_SECURE_SETTINGS,
// which no screen can grant: it is given once from a computer with
// `adb shell pm grant <package> android.permission.WRITE_SECURE_SETTINGS`
// (GraySheet shows the line). Without it nothing is touched.
class Grayscale private constructor(private val context: Context) {

    private val store = ExtrasStore.get(context)

    fun canWrite(): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    // [packageName]: the user's app in front now, or null for none (home,
    // k4cher's own screens, the guard stopping).
    @Synchronized
    fun follow(packageName: String?) {
        val extras = store.current()
        val level = packageName?.let { FocusStore.get(context).levelOf(it) }
        val guarded = packageName != null && Essentials.get(context).isGuarded(packageName)
        val want = GrayRules.wanted(extras, level, guarded)
        if ((want || extras.graySaved != null) && canWrite()) {
            runLogged("grey screen") { apply(GrayRules.step(want, extras.graySaved, read())) }
        }
    }

    // Nothing of the user's in front: their own colours back, if k4cher's
    // grey was on (a switch turned off, the guard stopping, a fresh start).
    fun release() = follow(null)

    private fun apply(step: GrayRules.Step) {
        when (step) {
            GrayRules.Step.Keep -> Unit
            is GrayRules.Step.Apply -> {
                // Saved before anything changes, so it can always be given back.
                store.update { it.copy(graySaved = step.save) }
                write(GrayRules.ON, GrayRules.MONOCHROMACY)
            }
            is GrayRules.Step.Restore -> {
                write(step.saved.enabled, step.saved.mode)
                store.update { it.copy(graySaved = null) }
            }
        }
    }

    private fun read() = GrayRules.Saved(
        Settings.Secure.getString(context.contentResolver, GrayRules.ENABLED_KEY),
        Settings.Secure.getString(context.contentResolver, GrayRules.MODE_KEY)
    )

    // The mode first: the switch going on shows whatever mode is set.
    private fun write(enabled: String?, mode: String?) {
        Settings.Secure.putString(context.contentResolver, GrayRules.MODE_KEY, mode)
        Settings.Secure.putString(context.contentResolver, GrayRules.ENABLED_KEY, enabled)
    }

    companion object {
        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: Grayscale? = null

        fun get(context: Context): Grayscale = instance ?: synchronized(this) {
            instance ?: Grayscale(context.applicationContext).also { instance = it }
        }

        // The exact line for this build, its package id read at run time.
        fun grantCommand(context: Context): String =
            "adb shell pm grant ${context.packageName} ${Manifest.permission.WRITE_SECURE_SETTINGS}"
    }
}
