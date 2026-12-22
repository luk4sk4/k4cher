package com.supernova.launcher.k4cher.guard

import android.app.Activity
import android.content.Intent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import com.supernova.launcher.R
import com.supernova.launcher.SupernovaAccessibilityService
import com.supernova.launcher.databinding.ActivityK4cherGateBinding
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.GateActivity

// k4cher: what the system-wide guard adds to the gate. With the service on,
// passing asks for how long ("5 · 15 · 30 min"), and that session is what
// lets the app through until it ends. An app resting after its session
// shows the rest left instead of a countdown, with no way in. Put up over
// an app by the service, the gate leaves for home on "Mejor no" or back,
// and opens a free app itself.
class GateSession(private val activity: ComponentActivity, private val binding: ActivityK4cherGateBinding) {

    private val intent: Intent = activity.intent
    private val packageName = intent.getStringExtra(GateActivity.EXTRA_PACKAGE).orEmpty()
    private val store = GuardStore.get(activity)
    private var minutes = store.current().sessionMinutes

    val overApp: Boolean = intent.getBooleanExtra(EXTRA_OVER_APP, false)

    // Until when the app rests; 0 when it doesn't. The rest can end with
    // the gate up: it is the gate's ordinary wait from then on.
    private val restUntilMs: Long = intent.getLongExtra(EXTRA_REST_UNTIL, 0L)
    val resting: Boolean get() = restUntilMs > System.currentTimeMillis()

    init {
        if (overApp) {
            // Over an app, while up, so the app under it doesn't call up a second gate.
            activity.lifecycle.addObserver(
                androidx.lifecycle.LifecycleEventObserver { _, event ->
                    if (event == androidx.lifecycle.Lifecycle.Event.ON_START) GuardCover.showing = true
                    if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) GuardCover.showing = false
                }
            )
            activity.onBackPressedDispatcher.addCallback(
                activity,
                object : OnBackPressedCallback(true) {
                    override fun handleOnBackPressed() = refuse()
                }
            )
        }
        if (resting) showRest() else if (SupernovaAccessibilityService.isRunning()) showChoices()
    }

    // The minutes left of the rest, on the field where the countdown goes.
    fun showRest() {
        val left = ((restUntilMs - System.currentTimeMillis() + MINUTE_MS - 1) / MINUTE_MS).coerceAtLeast(1)
        binding.gateCount.visibility = View.VISIBLE
        binding.gateCount.text = activity.getString(R.string.k4cher_duration_m, left.toInt())
        binding.gateSubtitle.text = activity.getString(
            R.string.k4cher_guard_rest_until, com.supernova.launcher.AppFormat.time(activity, restUntilMs)
        )
        binding.gateReason.visibility = View.GONE
        binding.gateOpen.visibility = View.GONE
        binding.gateSession.visibility = View.GONE
    }

    // The rest ran out with the gate up: the way in, as on any gate.
    fun endRest(askReason: Boolean) {
        binding.gateOpen.visibility = View.VISIBLE
        binding.gateReason.visibility = if (askReason) View.VISIBLE else View.GONE
        if (SupernovaAccessibilityService.isRunning()) showChoices()
    }

    private fun showChoices() {
        binding.gateSession.visibility = View.VISIBLE
        val choices = (GuardState.SESSION_CHOICES + minutes).distinct().sorted()
        ChoiceRow(binding.gateSessionChoices, choices, { activity.getString(R.string.k4cher_duration_m, it) }) {
            minutes = it
        }.mark(minutes)
    }

    // The gate let the app through: count the open (one count for every
    // way in) and, with the service on, start its session.
    fun pass() {
        FocusStore.get(activity).recordOpen(packageName)
        if (SupernovaAccessibilityService.isRunning()) {
            val now = System.currentTimeMillis()
            val reason = binding.gateReason.text.toString()
            store.update { GuardPolicy.startSession(it, packageName, minutes, now, reason) }
        }
        if (overApp) {
            activity.finish()
        } else {
            activity.setResult(Activity.RESULT_OK, Intent().putExtra(GateActivity.EXTRA_PACKAGE, packageName))
            activity.finish()
        }
    }

    fun refuse() {
        if (overApp) GateIntents.home(activity)
        activity.finish()
    }

    fun choose(key: String) {
        if (overApp) {
            GateIntents.launchKey(activity, key)
        } else {
            activity.setResult(Activity.RESULT_OK, Intent().putExtra(GateActivity.EXTRA_CHOSEN, key))
        }
        activity.finish()
    }

    companion object {
        const val EXTRA_OVER_APP = "k4cher.overApp"
        const val EXTRA_REST_UNTIL = "k4cher.restUntil"
        private const val MINUTE_MS = 60_000L
    }
}
