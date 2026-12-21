package com.supernova.launcher.k4cher.guard

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.view.View
import androidx.activity.ComponentActivity
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.data.LabelOrder
import com.supernova.launcher.databinding.ActivityK4cherFocusBinding
import com.supernova.launcher.k4cher.CensorLevel
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.campo.CampoDialogs
import com.supernova.launcher.ui.AppChecklist
import java.time.ZonedDateTime

// k4cher: a focus, BlockIt's way. Off: how long, and the maleta, the apps
// that come along (the free apps to start with); "empezar". On: until when,
// and the paracaídas left today to end it early. The phone, Settings and
// k4cher are never packed because they are never blocked (Essentials).
class FocusStarter(private val activity: ComponentActivity, private val binding: ActivityK4cherFocusBinding) {

    private val store = GuardStore.get(activity)
    private val levels = FocusStore.get(activity)
    private var minutes = LENGTHS[1]
    private var maleta: Set<String>? = null

    init {
        ChoiceRow(binding.focusLengths, LENGTHS, ::lengthLabel) { minutes = it }.mark(minutes)
        binding.focusMaleta.setOnClickListener { pickMaleta() }
    }

    fun render(state: GuardState) {
        val block = GuardPolicy.activeBlocks(state, ZonedDateTime.now()).firstOrNull { it.isFocus }
        val left = state.parachutesLeft(GuardStore.today())
        binding.focusStartRows.visibility = if (block == null) View.VISIBLE else View.GONE
        binding.focusParachutes.text = if (left > 0) {
            activity.resources.getQuantityString(R.plurals.k4cher_focus_parachutes_left, left, left)
        } else {
            activity.getString(R.string.k4cher_guard_parachute_none)
        }
        if (block == null) {
            binding.focusState.setText(R.string.k4cher_focus_off)
            binding.focusMaleta.text = maletaText()
            binding.focusAction.visibility = View.VISIBLE
            binding.focusAction.setText(R.string.k4cher_focus_start)
            binding.focusAction.setOnClickListener { start() }
        } else {
            binding.focusState.text = activity.getString(
                R.string.k4cher_guard_focus_until, AppFormat.time(activity, block.untilMs)
            )
            binding.focusAction.visibility = if (left > 0) View.VISIBLE else View.GONE
            binding.focusAction.setText(R.string.k4cher_guard_parachute_use)
            binding.focusAction.setOnClickListener { parachute(block, left) }
        }
    }

    private fun start() {
        val until = System.currentTimeMillis() + minutes * MINUTE_MS
        val packed = maleta ?: defaultMaleta()
        store.update { it.copy(focus = Focus(until, packed)) }
    }

    private fun parachute(block: Block, left: Int) {
        CampoDialogs.builder(activity)
            .setTitle(R.string.k4cher_guard_parachute_title)
            .setMessage(activity.getString(R.string.k4cher_guard_parachute_focus, left - 1))
            .setPositiveButton(R.string.k4cher_guard_parachute_use) { _, _ ->
                store.update { GuardPolicy.useParachute(it, block, GuardStore.today()) }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun apps(): List<ActivityInfo> {
        val pm = activity.packageManager
        val essentials = Essentials.get(activity)
        val found = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY
        ).map { it.activityInfo }.filterNot { essentials.isEssential(it.packageName) }.distinctBy { it.packageName }
        return LabelOrder.sorted(found) { it.loadLabel(pm) }
    }

    private fun defaultMaleta(): Set<String> =
        apps().map { it.packageName }.filterTo(mutableSetOf()) { levels.levelOf(it) == CensorLevel.FREE }

    private fun maletaText(): String {
        val pm = activity.packageManager
        val packed = maleta ?: defaultMaleta()
        val names = apps().filter { it.packageName in packed }.map { it.loadLabel(pm).toString() }
        val shown = names.take(SHOWN).joinToString(" · ")
        val more = if (names.size > SHOWN) " +${names.size - SHOWN}" else ""
        val list = shown.ifEmpty { activity.getString(R.string.k4cher_focus_maleta_empty) } + more
        return activity.getString(R.string.k4cher_focus_maleta_line, list)
    }

    private fun pickMaleta() {
        val pm = activity.packageManager
        val apps = apps()
        val packed = maleta ?: defaultMaleta()
        val checked = apps.map { it.packageName in packed }.toBooleanArray()
        AppChecklist(
            CampoDialogs.sheetContext(activity), apps, checked, { it.loadIcon(pm) }, { it.loadLabel(pm).toString() }
        ).show(activity.getString(R.string.k4cher_focus_maleta)) { ticks ->
            maleta = apps.indices.filter { ticks[it] }.mapTo(mutableSetOf()) { apps[it].packageName }
            binding.focusMaleta.text = maletaText()
        }
    }

    private fun lengthLabel(m: Int): String {
        val hours = m / MINUTES_PER_HOUR
        val rest = m % MINUTES_PER_HOUR
        return when {
            hours == 0 -> activity.getString(R.string.k4cher_duration_m, m)
            rest == 0 -> activity.getString(R.string.k4cher_duration_h, hours)
            else -> activity.getString(R.string.k4cher_duration_hm, hours, rest)
        }
    }

    private companion object {
        val LENGTHS = listOf(25, 50, 90, 120, 240)
        const val MINUTE_MS = 60_000L
        const val MINUTES_PER_HOUR = 60
        const val SHOWN = 4
    }
}
