package com.supernova.launcher.k4cher.extras

import android.app.Activity
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.supernova.launcher.R
import com.supernova.launcher.runLogged

// k4cher: the device admin behind uninstall protection (Protection). It
// asks for no policy at all (xml/k4cher_admin.xml): being an active admin
// is enough for Android to refuse uninstalling, force-stopping or clearing
// k4cher until it is switched off. Apart from Supernova's own admin, which
// can lock the screen.
class K4cherAdmin : DeviceAdminReceiver() {

    // Shown by Android over its "switch off" button.
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        context.getString(R.string.k4cher_protect_disable_warning)

    companion object {
        fun component(context: Context): ComponentName = ComponentName(context, K4cherAdmin::class.java)

        fun isActive(context: Context): Boolean =
            context.getSystemService(DevicePolicyManager::class.java)?.isAdminActive(component(context)) == true

        // Android's own screen, with the explanation above its button.
        fun ask(activity: Activity) {
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(activity))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, activity.getString(R.string.k4cher_protect_why))
            runLogged("ask device admin") { activity.startActivity(intent) }
        }

        // An app may always give up its own admin.
        fun remove(context: Context) {
            runLogged("remove device admin") {
                context.getSystemService(DevicePolicyManager::class.java)?.removeActiveAdmin(component(context))
            }
        }
    }
}
