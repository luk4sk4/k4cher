package com.supernova.launcher.k4cher.campo.lock

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.core.content.ContextCompat
import com.supernova.launcher.LauncherActivity
import com.supernova.launcher.k4cher.campo.CampoStore

// k4cher CAMPO lock screen: Android lets no app replace the keyguard, so
// CAMPO puts its own screen over it (LockActivity, shown when locked) the
// moment the screen goes off, ready for when it comes back on.
//
// Why at SCREEN_OFF, from the application: that broadcast only reaches
// receivers registered at run time, so it needs a live process, and a home
// app's is one (the system keeps the home's process). Apps in the
// background may not start activities (API 29+), but the default home app
// is exempt: Android 15 logs these starts as BAL_ALLOW_ALLOWLISTED_COMPONENT
// with another app in front past the 10 s grace. Started as the screen goes
// off, it is drawn before the screen comes back on. The usual alternative,
// a full-screen-intent notification, needs a permission Android 14 keeps
// for calling and alarm apps, and would post a notification each time.
object LockScreen {

    // The clock field's warmth as INICIO last drew it (CampoClock), so the
    // lock screen shows the same colour without reading usage again.
    @Volatile
    var warmth: Float = 0f

    private const val EXTRA_OPEN_PACKAGE = "k4cher.lock.OPEN_PACKAGE"
    private const val EXTRA_OPEN_USER = "k4cher.lock.OPEN_USER"

    fun install(app: Application) {
        // Read now: the process may have been started for something else
        // (the notification listener) with nothing else asking yet, and
        // the store's first read must be in before the screen goes off.
        CampoStore.get(app)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) onScreenOff(context)
            }
        }
        ContextCompat.registerReceiver(
            app, receiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun onScreenOff(context: Context) {
        val campo = CampoStore.get(context).snapshot.value ?: return
        if (!LockRules.showAtScreenOff(campo.enabled, campo.lockScreen, inCall(context))) return
        com.supernova.launcher.runLogged("show CAMPO lock screen") {
            context.startActivity(
                Intent(context, LockActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            )
        }
    }

    // A call, a ringing phone, a video call: the audio mode says so without
    // the phone-state permission.
    private fun inCall(context: Context): Boolean {
        val mode = context.getSystemService(AudioManager::class.java)?.mode ?: return false
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
    }

    // Opens [packageName] through the launcher, so a censored app still
    // meets its gate. The launcher reads it back with [takeOpen].
    fun openThroughLauncher(context: Context, packageName: String, userSerial: Long) {
        context.startActivity(
            Intent(context, LauncherActivity::class.java)
                .putExtra(EXTRA_OPEN_PACKAGE, packageName)
                .putExtra(EXTRA_OPEN_USER, userSerial)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    // The app a lock screen mark asked for, once; null for any other intent.
    fun takeOpen(intent: Intent): Pair<String, Long>? {
        val packageName = intent.getStringExtra(EXTRA_OPEN_PACKAGE) ?: return null
        val user = intent.getLongExtra(EXTRA_OPEN_USER, 0L)
        intent.removeExtra(EXTRA_OPEN_PACKAGE)
        intent.removeExtra(EXTRA_OPEN_USER)
        return packageName to user
    }
}
