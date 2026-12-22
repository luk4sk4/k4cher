package com.supernova.launcher.k4cher.guard

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ActivityK4cherFocusBinding
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.k4cher.campo.reading.ReadingViews
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// k4cher: ajustes · foco. Turning the system-wide guard on (GuardSetup), a
// focus (FocusStarter), how long the gate's sessions last and the rest
// after them, the paracaídas a day, and the schedules (ScheduleList).
// Reached from INICIO's focus line, the widgets page and the app's
// shortcut.
class FocusActivity : FragmentActivity() {

    private lateinit var binding: ActivityK4cherFocusBinding
    private val store by lazy { GuardStore.get(this) }
    private lateinit var setup: GuardSetup
    private lateinit var starter: FocusStarter
    private lateinit var schedules: ScheduleList

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(R.color.campo_bg)
        binding = ActivityK4cherFocusBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ReadingViews.insetScroll(binding.focusScroll)
        FieldDrawable.paint(binding.focusSetup, R.color.campo_page_widgets)
        FieldDrawable.paint(binding.focusField, R.color.campo_page_tasks)
        FieldDrawable.paint(binding.focusSettings, R.color.campo_page_readings)
        FieldDrawable.paint(binding.focusSchedules, R.color.campo_page_calendar)
        setup = GuardSetup(this, binding)
        starter = FocusStarter(this, binding)
        schedules = ScheduleList(this, binding)
        settings()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    store.state.collect {
                        starter.render(it)
                        schedules.render(it.schedules)
                    }
                }
                // A focus ends by the clock too.
                while (true) {
                    delay(RECHECK_MS)
                    starter.render(store.current())
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        setup.render()
    }

    private fun settings() {
        val state = store.current()
        val minutes = { m: Int -> getString(R.string.k4cher_duration_m, m) }
        val sessions = (GuardState.SESSION_CHOICES + state.sessionMinutes).distinct().sorted()
        ChoiceRow(binding.focusSessionLengths, sessions, minutes) { m ->
            store.update { it.copy(sessionMinutes = m) }
        }.mark(state.sessionMinutes)
        val rests = (GuardState.COOLDOWN_CHOICES + state.cooldownMinutes).distinct().sorted()
        val rest = { m: Int -> if (m == 0) getString(R.string.k4cher_focus_rest_none) else minutes(m) }
        lateinit var restRow: ChoiceRow<Int>
        restRow = ChoiceRow(binding.focusRests, rests, rest) { m ->
            if (GuardLock.refusesSettings(this)) {
                restRow.mark(store.current().cooldownMinutes)
            } else {
                store.update { it.copy(cooldownMinutes = m) }
            }
        }
        restRow.mark(state.cooldownMinutes)
        val counts = (0..GuardState.MAX_PARACHUTES).toList()
        lateinit var countRow: ChoiceRow<Int>
        countRow = ChoiceRow(binding.focusParachuteCounts, counts, { AppFormat.number(this, it) }) { n ->
            if (GuardLock.refusesSettings(this)) {
                countRow.mark(store.current().parachutesPerDay)
            } else {
                store.update { it.copy(parachutesPerDay = n) }
            }
        }
        countRow.mark(state.parachutesPerDay)
    }

    companion object {
        private const val RECHECK_MS = 30_000L

        fun open(context: Context) {
            // Fresh each time, from the top: where it stands first.
            val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            context.startActivity(Intent(context, FocusActivity::class.java).addFlags(flags))
        }
    }
}
