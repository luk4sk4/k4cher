package com.supernova.launcher.k4cher.guard

import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ActivityK4cherGuardBinding
import com.supernova.launcher.k4cher.UsageReader
import com.supernova.launcher.k4cher.UsageTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// k4cher: the end of a session on GuardActivity, after Defang's end card:
// "se acabó", what the app was opened for, how long in it today, and "alargar", once a day per app,
// which first asks for a reason and a 30 s wait that only runs while the
// card is in front.
class GuardExtension(
    private val activity: ComponentActivity,
    private val binding: ActivityK4cherGuardBinding,
    private val packageName: String,
    private val label: String,
    private val onExtended: () -> Unit
) {
    private val store = GuardStore.get(activity)
    private var asked = false
    private var remaining = WAIT_SECONDS

    init {
        binding.guardKind.text = label
        binding.guardUntil.setText(R.string.k4cher_guard_end_title)
        binding.guardUntilHint.visibility = View.GONE
        // What the user came for, in their own words: did they get it?
        store.current().reasons[packageName]?.let {
            binding.guardCameFor.text = activity.getString(R.string.k4cher_guard_came_for, it)
            binding.guardCameFor.visibility = View.VISIBLE
        }
        binding.guardReason.doAfterTextChanged { renderButton() }
        activity.lifecycleScope.launch {
            val spent = withContext(Dispatchers.IO) { UsageReader.todayMillis(activity, packageName) }
            binding.guardHeadline.text = spent?.let {
                activity.getString(R.string.k4cher_guard_end_spent, duration(it), label)
            } ?: activity.getString(R.string.k4cher_guard_end_plain)
        }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    delay(TICK_MS)
                    if (asked && remaining > 0) {
                        remaining--
                        renderButton()
                    }
                }
            }
        }
    }

    fun render() {
        val rest = store.current().cooldownMinutes
        binding.guardDetail.text = if (rest > 0) {
            activity.getString(R.string.k4cher_guard_end_rest, rest)
        } else {
            ""
        }
        binding.guardDetail.visibility = if (rest > 0) View.VISIBLE else View.GONE
        renderButton()
    }

    private fun renderButton() {
        val allowed = GuardPolicy.canExtend(store.current(), packageName, GuardStore.today())
        binding.guardExtend.visibility = if (asked && allowed) View.VISIBLE else View.GONE
        binding.guardExtendWait.text = if (remaining > 0) {
            activity.getString(R.string.k4cher_gate_wait, remaining)
        } else {
            activity.getString(R.string.k4cher_guard_extend_ready)
        }
        val ready = asked && remaining == 0 && reason().length >= MIN_REASON
        GuardLinks.render(
            binding.guardOn,
            if (allowed) activity.getString(R.string.k4cher_guard_extend, GuardState.EXTEND_MINUTES) else null,
            activity.getString(R.string.k4cher_guard_extend_used),
            waiting = asked && !ready
        ) { press(ready) }
    }

    private fun press(ready: Boolean) {
        when {
            !asked -> {
                asked = true
                renderButton()
                binding.guardReason.requestFocus()
            }
            ready -> {
                store.update { GuardPolicy.extend(it, packageName, System.currentTimeMillis(), GuardStore.today()) }
                onExtended()
            }
            remaining == 0 -> Toast.makeText(activity, R.string.k4cher_gate_reason_needed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun reason(): String = binding.guardReason.text.toString().trim()

    private fun duration(ms: Long): String {
        val (hours, minutes) = UsageTime.hoursAndMinutes(ms)
        return when {
            hours > 0 -> activity.getString(R.string.k4cher_duration_hm, hours, minutes)
            minutes > 0 -> activity.getString(R.string.k4cher_duration_m, minutes)
            else -> activity.getString(R.string.k4cher_duration_under)
        }
    }

    private companion object {
        const val WAIT_SECONDS = 30
        const val TICK_MS = 1_000L
        const val MIN_REASON = 3
    }
}
