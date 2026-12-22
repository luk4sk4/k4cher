package com.supernova.launcher.k4cher

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R
import com.supernova.launcher.data.LabelOrder
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.k4cher.guard.Essentials
import com.supernova.launcher.k4cher.guard.GateIntents
import com.supernova.launcher.k4cher.guard.GuardLock
import com.supernova.launcher.k4cher.guard.GuardPolicy
import com.supernova.launcher.k4cher.guard.GuardStore
import com.supernova.launcher.k4cher.guard.Verdict
import java.time.ZonedDateTime

// k4cher's hook into the launcher: every app and shortcut launch asks
// intercept() first. A FREE app goes straight through; any other shows the
// gate, and the launch it held runs only if the gate says so.
//
// Made while the activity is constructed (it registers for a result).
class Gate(
    private val activity: ComponentActivity,
    // The apps the gate may offer instead, as the drawer lists them.
    private val apps: () -> List<LaunchableApp>,
    // Opens a free app the gate picked, without asking again.
    private val launchFree: (LaunchableApp) -> Unit
) {
    // Lazy: the gate is built while its activity is, before it has a context.
    // The activity's onCreate makes it, so the file is read before any tap.
    private val store by lazy { FocusStore.get(activity) }

    init {
        activity.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onCreate(owner: androidx.lifecycle.LifecycleOwner) {
                FocusStore.get(activity)
            }
        })
    }
    private var held: Held? = null

    private class Held(val packageName: String, val launch: () -> Unit)

    private val result = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val pending = held
        held = null
        if (res.resultCode != android.app.Activity.RESULT_OK) return@registerForActivityResult
        val chosen = res.data?.getStringExtra(GateActivity.EXTRA_CHOSEN)
        if (chosen == null) {
            // A launcher recreated while the gate was up (a rotation, a theme
            // switch) lost the held launch: open the app itself instead. The
            // gate counted the open (GateSession.pass).
            val pkg = pending?.packageName ?: res.data?.getStringExtra(GateActivity.EXTRA_PACKAGE)
                ?: return@registerForActivityResult
            pending?.launch?.invoke() ?: apps().firstOrNull { it.packageName == pkg }?.let(launchFree)
        } else {
            apps().firstOrNull { keyOf(it) == chosen }?.let(launchFree)
        }
    }

    fun levelOf(packageName: String): CensorLevel = store.levelOf(packageName)

    // True when the gate took the launch over; the caller then does nothing.
    // The guard's verdict first (k4cher/guard): an app inside its session
    // opens, one resting meets the gate without a way in, and a focus or a
    // schedule shows its card instead.
    fun intercept(packageName: String, label: String, launch: () -> Unit): Boolean {
        val verdict = GuardPolicy.decide(
            packageName, store.levelOf(packageName), Essentials.get(activity).isEssential(packageName),
            GuardStore.get(activity).current(), ZonedDateTime.now()
        )
        when (verdict) {
            Verdict.Allow -> Unit
            is Verdict.Blocked -> activity.startActivity(GateIntents.card(activity, packageName, end = false))
            else -> showGate(packageName, label, (verdict as? Verdict.Cooldown)?.untilMs, launch)
        }
        return verdict != Verdict.Allow
    }

    private fun showGate(packageName: String, label: String, restUntilMs: Long?, launch: () -> Unit) {
        val target = apps().firstOrNull { it.packageName == packageName }
        val free = LabelOrder.sorted(
            // k4cher's own entries (Settings) are never gated, but no way out either.
            apps().filter {
                it.packageName != packageName && it.packageName != activity.packageName &&
                    store.levelOf(it.packageName) == CensorLevel.FREE
            }
                .distinctBy { keyOf(it) }
        ) { it.label }
        held = Held(packageName, launch)
        result.launch(
            GateIntents.gate(
                activity, packageName, target?.label ?: label,
                free.map { GateIntents.FreeApp(keyOf(it), it.label) }, restUntilMs
            )
        )
    }

    // "Censorship: Censored" in an app's menu; the dialog picks the level.
    fun rowLabel(packageName: String): String =
        activity.getString(R.string.k4cher_censor_row, levelName(activity, store.levelOf(packageName)))

    fun pickLevel(packageName: String, label: String) {
        choose(activity.getString(R.string.k4cher_censor_title, label), store.levelOf(packageName)) {
            setLevel(listOf(packageName), it)
        }
    }

    // A drawer group (a category) sets every one of its apps at once. The
    // tick starts on the level they share, or none when they differ.
    fun pickGroupLevel(groupName: String, members: List<LaunchableApp>) {
        val packages = members.map { it.packageName }.distinct()
        if (packages.isEmpty()) return
        val shared = packages.map(store::levelOf).distinct().singleOrNull()
        choose(activity.getString(R.string.k4cher_censor_group_title, groupName), shared) {
            setLevel(packages, it)
        }
    }

    private fun setLevel(packages: List<String>, level: CensorLevel) {
        if (!GuardLock.refusesLevel(activity, packages, level)) store.setLevel(packages, level)
    }

    private fun choose(title: String, current: CensorLevel?, onPick: (CensorLevel) -> Unit) {
        val options = ORDER.map { levelDescription(activity, it) }.toTypedArray()
        MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setSingleChoiceItems(options, current?.let(ORDER::indexOf) ?: -1) { dialog, which ->
                onPick(ORDER[which])
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    companion object {
        private val ORDER = listOf(CensorLevel.CENSORED, CensorLevel.HALF, CensorLevel.FREE)

        fun keyOf(app: LaunchableApp): String = GateActivity.key(app.packageName, app.className, app.userSerial)

        // How an app is drawn: the phone, Settings and the rest that nothing
        // ever blocks (Essentials) look free, because they are.
        fun shownLevel(context: Context, packageName: String, level: CensorLevel): CensorLevel =
            if (Essentials.get(context).isEssential(packageName)) CensorLevel.FREE else level

        // "Gmail, Censored": what the dimming says, for a screen reader.
        fun spokenLabel(context: Context, label: String, level: CensorLevel): String =
            if (level == CensorLevel.FREE) label else "$label, ${levelName(context, level)}"

        fun levelName(context: Context, level: CensorLevel): String = context.getString(
            when (level) {
                CensorLevel.CENSORED -> R.string.k4cher_level_censored
                CensorLevel.HALF -> R.string.k4cher_level_half
                CensorLevel.FREE -> R.string.k4cher_level_free
            }
        )

        private fun levelDescription(context: Context, level: CensorLevel): String = context.getString(
            when (level) {
                CensorLevel.CENSORED -> R.string.k4cher_level_censored_desc
                CensorLevel.HALF -> R.string.k4cher_level_half_desc
                CensorLevel.FREE -> R.string.k4cher_level_free_desc
            }
        )
    }
}
