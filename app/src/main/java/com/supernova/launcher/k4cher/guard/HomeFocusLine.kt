package com.supernova.launcher.k4cher.guard

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

// k4cher CAMPO: INICIO's focus line, in the clock field under the reading
// one. "en foco hasta las 18:30" (or a schedule's "noche · hasta las 07:00")
// while a block runs, else a faint "foco · empezar uno". If the guard is
// switched on but Android stopped it (GuardHealth), it says so instead,
// since no block holds then. Either way a tap goes to ajustes · foco.
class HomeFocusLine(private val activity: ComponentActivity, root: View) {

    private val line: TextView = root.findViewById(R.id.campoFocus)
    private val store = GuardStore.get(activity)

    init {
        line.setOnClickListener { FocusActivity.open(activity) }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { store.state.collect { render(it) } }
                while (true) {
                    delay(RECHECK_MS)
                    render(store.current())
                }
            }
        }
    }

    private fun render(state: GuardState) {
        if (GuardHealth.stopped(activity)) {
            line.setText(R.string.k4cher_focus_entry_stopped)
            line.alpha = 1f
            return
        }
        val block = GuardPolicy.activeBlocks(state, ZonedDateTime.now()).firstOrNull()
        if (block == null) {
            line.setText(R.string.k4cher_focus_entry_off)
            line.alpha = IDLE
            return
        }
        val until = AppFormat.time(activity, block.untilMs)
        val text = if (block.isFocus) {
            activity.getString(R.string.k4cher_focus_entry_on, until)
        } else {
            "${block.name} · ${activity.getString(R.string.k4cher_guard_schedule_until, until)}"
        }
        line.alpha = 1f
        line.text = SpannableString(text).apply {
            setSpan(StyleSpan(Typeface.ITALIC), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private companion object {
        const val IDLE = 0.55f
        const val RECHECK_MS = 30_000L
    }
}
