package com.supernova.launcher.k4cher.guard

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import android.os.UserManager
import com.supernova.launcher.data.LabelOrder
import com.supernova.launcher.k4cher.CensorLevel
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.GateActivity
import com.supernova.launcher.k4cher.GatePolicy

// k4cher: the one way the gate and the guard's cards are asked for, from
// the launcher's own launches and from the accessibility service alike, so
// opens are counted and waits grow the same whichever way an app came up.
object GateIntents {

    class FreeApp(val key: String, val label: String)

    fun gate(
        context: Context,
        packageName: String,
        label: String,
        free: List<FreeApp>,
        restUntilMs: Long?
    ): Intent {
        val focus = FocusStore.get(context)
        val level = focus.levelOf(packageName)
        val opens = focus.opensToday(packageName)
        return Intent(context, GateActivity::class.java)
            .putExtra(GateActivity.EXTRA_PACKAGE, packageName)
            .putExtra(GateActivity.EXTRA_LABEL, label)
            .putExtra(GateActivity.EXTRA_LEVEL, level.name)
            .putExtra(GateActivity.EXTRA_WAIT, GatePolicy.waitSeconds(level, opens))
            .putExtra(GateActivity.EXTRA_OPENS_TODAY, opens)
            .putExtra(GateSession.EXTRA_REST_UNTIL, restUntilMs ?: 0L)
            .putStringArrayListExtra(GateActivity.EXTRA_FREE_KEYS, ArrayList(free.map { it.key }))
            .putStringArrayListExtra(GateActivity.EXTRA_FREE_LABELS, ArrayList(free.map { it.label }))
    }

    // From the service: the app is already in front, under the gate.
    fun gateOver(context: Context, packageName: String, restUntilMs: Long?): Intent =
        gate(context, packageName, label(context, packageName), freeApps(context, packageName), restUntilMs)
            .putExtra(GateSession.EXTRA_OVER_APP, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    // A focus or schedule card, or the end of a session; [protect] for the
    // device admin screens kept closed during one.
    fun card(context: Context, packageName: String, end: Boolean, protect: Boolean = false): Intent =
        Intent(context, GuardActivity::class.java)
            .putExtra(GuardActivity.EXTRA_PACKAGE, packageName)
            .putExtra(GuardActivity.EXTRA_END, end)
            .putExtra(GuardActivity.EXTRA_PROTECT, protect)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    fun label(context: Context, packageName: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault(packageName)

    // The free apps of the app list, as the drawer would offer them.
    private fun freeApps(context: Context, except: String): List<FreeApp> {
        val focus = FocusStore.get(context)
        val serial = context.getSystemService(UserManager::class.java)?.getSerialNumberForUser(Process.myUserHandle())
            ?: 0L
        val pm = context.packageManager
        val found = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY
        ).map { it.activityInfo }.filter {
            it.packageName != except && it.packageName != context.packageName &&
                focus.levelOf(it.packageName) == CensorLevel.FREE
        }.map { FreeApp(GateActivity.key(it.packageName, it.name, serial), it.loadLabel(pm).toString()) }
        return LabelOrder.sorted(found.distinctBy { it.key }) { it.label }
    }

    // Opens a free app picked on a gate put up over another app.
    fun launchKey(context: Context, key: String) {
        val parts = key.split('/')
        if (parts.size < 2) return
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(parts[0], parts[1]))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { context.startActivity(intent) }
    }

    fun homeIntent(): Intent =
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun home(context: Context) = context.startActivity(homeIntent())
}
