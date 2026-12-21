package com.supernova.launcher.k4cher.guard

import android.content.Context
import android.os.Process
import android.os.SystemClock
import com.supernova.launcher.SupernovaAccessibilityService

// k4cher: whether the guard is switched on but not there. When k4cher's
// process dies while its accessibility service is bound (a crash), Android
// marks the service as broken and doesn't bind it again until the user
// switches it off and on: it still reads as on in Settings, and nothing
// guards. INICIO, the widgets row and foco say so, with the way back. A
// moment after the process starts the service may simply not have
// connected yet, so that moment doesn't count.
object GuardHealth {

    private const val GRACE_MS = 10_000L

    fun stopped(context: Context): Boolean =
        SupernovaAccessibilityService.isEnabled(context) &&
            !SupernovaAccessibilityService.isRunning() &&
            SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime() > GRACE_MS
}
