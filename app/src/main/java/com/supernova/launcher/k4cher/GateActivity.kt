package com.supernova.launcher.k4cher

import android.animation.ValueAnimator
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ActivityK4cherGateBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// k4cher: the pause in front of a censored or half-censored app. It only
// decides; the launcher does the opening (its animation, its shortcuts),
// told by the result: OK opens the app asked for, OK with EXTRA_CHOSEN opens
// that free app instead, anything else opens nothing (as when the user picks
// reading instead, GateReading).
//
// The countdown only runs while this screen is in front: leaving to wait it
// out somewhere else doesn't count.
class GateActivity : ComponentActivity() {

    private lateinit var binding: ActivityK4cherGateBinding
    private var remaining = 0
    private var level = CensorLevel.CENSORED
    private var breathingIn = true
    private var wait = 0
    private lateinit var fields: com.supernova.launcher.k4cher.campo.GateFields
    private lateinit var session: com.supernova.launcher.k4cher.guard.GateSession

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // CAMPO's ground on the window itself, not under the layout too.
        window.setBackgroundDrawableResource(R.color.campo_bg)
        binding = ActivityK4cherGateBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyInsets()

        val label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
        wait = intent.getIntExtra(EXTRA_WAIT, 0)
        val opens = intent.getIntExtra(EXTRA_OPENS_TODAY, 0)
        level = CensorLevel.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_LEVEL) }
            ?: CensorLevel.CENSORED
        session = com.supernova.launcher.k4cher.guard.GateSession(this, binding)
        // Resting after a session: no countdown and no way in, only the rest left.
        remaining = if (session.resting) 0 else savedInstanceState?.getInt(STATE_REMAINING) ?: wait

        binding.gateTitle.text = label
        binding.gateField.contentDescription = getString(R.string.k4cher_gate_title, label)
        fields = com.supernova.launcher.k4cher.campo.GateFields(this, binding.gateField, binding.gateBreath, level)
        binding.gateOpens.text = if (opens == 0) {
            getString(R.string.k4cher_gate_opens_none)
        } else {
            resources.getQuantityString(R.plurals.k4cher_gate_opens, opens, opens)
        }
        binding.gateSubtitle.text = getString(R.string.k4cher_gate_wait, wait)
        // Half-censored apps are tools: the reason is asked only of censored ones.
        binding.gateReason.visibility = if (level == CensorLevel.CENSORED) View.VISIBLE else View.GONE
        binding.gateReason.doAfterTextChanged { renderButton() }

        binding.gateOpen.setOnClickListener { openTarget() }
        binding.gateNotNow.setOnClickListener { session.refuse() }

        // Reading first, above the free apps; it closes the gate on its own.
        com.supernova.launcher.k4cher.campo.reading.GateReading(this, binding.root)
        renderFree()
        renderButton()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                breathe()
                try {
                    if (session.resting) {
                        // The rest left, minute by minute; once over, the wait begins.
                        while (session.resting) {
                            delay(TICK_MS)
                            renderButton()
                        }
                        binding.gateSubtitle.text = getString(R.string.k4cher_gate_wait, wait)
                        session.endRest(askReason = level == CensorLevel.CENSORED)
                        remaining = wait
                        renderButton()
                    }
                    while (remaining > 0) {
                        delay(TICK_MS)
                        remaining--
                        renderButton()
                    }
                    kotlinx.coroutines.awaitCancellation()
                } finally {
                    // cancel() skips withEndAction, so the loop stops here.
                    binding.gateBreath.animate().cancel()
                }
            }
        }
    }

    // Read on every return, so it fills in once usage access is granted.
    override fun onResume() {
        super.onResume()
        val pkg = intent.getStringExtra(EXTRA_PACKAGE) ?: return
        lifecycleScope.launch {
            val spent = withContext(Dispatchers.IO) { UsageReader.todayMillis(this@GateActivity, pkg) }
            renderTime(spent)
        }
    }

    private fun renderTime(spent: Long?) {
        val time = binding.gateTime
        if (spent == null) {
            time.text = getString(R.string.k4cher_gate_time_grant)
            time.textSize = GRANT_SP
            time.alpha = DIMMED
            time.setOnClickListener { UsageReader.openAccessSettings(this) }
            return
        }
        time.setOnClickListener(null)
        time.isClickable = false
        time.textSize = STAT_SP
        time.alpha = 1f
        val (hours, minutes) = UsageTime.hoursAndMinutes(spent)
        val amount = when {
            hours > 0 -> getString(R.string.k4cher_duration_hm, hours, minutes)
            minutes > 0 -> getString(R.string.k4cher_duration_m, minutes)
            else -> getString(R.string.k4cher_duration_under)
        }
        time.text = getString(R.string.k4cher_gate_time, amount)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_REMAINING, remaining)
    }

    private fun applyInsets() {
        val content = binding.gateContent
        val top = content.paddingTop
        val bottom = content.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(view.paddingLeft, top + bars.top, view.paddingRight, bottom + bars.bottom)
            insets
        }
    }

    private fun reasonGiven(): Boolean =
        level != CensorLevel.CENSORED || binding.gateReason.text.toString().trim().length >= MIN_REASON

    private fun renderButton() {
        if (session.resting) {
            session.showRest()
            fields.showWait(0, 0)
            return
        }
        binding.gateCount.text = com.supernova.launcher.AppFormat.number(this, remaining)
        binding.gateCount.visibility = if (remaining > 0) View.VISIBLE else View.INVISIBLE
        binding.gateOpen.text = if (remaining > 0) {
            getString(R.string.k4cher_gate_open_in, remaining)
        } else {
            getString(R.string.k4cher_gate_open_anyway)
        }
        val ready = remaining == 0 && reasonGiven()
        binding.gateOpen.isEnabled = remaining == 0
        binding.gateOpen.alpha = if (ready) READY else WAITING
        // Underlined once it can be pressed, as a link would be.
        binding.gateOpen.paintFlags = if (ready) {
            binding.gateOpen.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        } else {
            binding.gateOpen.paintFlags and Paint.UNDERLINE_TEXT_FLAG.inv()
        }
        fields.showWait(remaining, wait)
    }

    private fun openTarget() {
        if (remaining > 0) return
        if (!reasonGiven()) {
            binding.gateReason.requestFocus()
            Toast.makeText(this, R.string.k4cher_gate_reason_needed, Toast.LENGTH_SHORT).show()
            return
        }
        session.pass()
    }

    // Four seconds in, four out, for as long as the screen is up: the core
    // of the field swells and brightens, then settles back.
    // Still with the system's animations removed: at no duration the swell
    // would only flicker.
    private fun breathe() {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            binding.gateBreathHint.visibility = View.INVISIBLE
            return
        }
        val core = binding.gateBreath
        val scale = if (breathingIn) BREATH_MAX_SCALE else BREATH_MIN_SCALE
        binding.gateBreathHint.setText(
            if (breathingIn) R.string.k4cher_gate_breathe_in else R.string.k4cher_gate_breathe_out
        )
        core.animate().scaleX(scale).scaleY(scale).alpha(if (breathingIn) 1f else BREATH_MIN_ALPHA)
            .setDuration(BREATH_MS)
            .withEndAction {
                breathingIn = !breathingIn
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) breathe()
            }
            .start()
    }

    // The free apps as one line of names, "Notas · Arduino · Música";
    // a tap on one opens it instead.
    private fun renderFree() {
        val free = intent.getStringArrayListExtra(EXTRA_FREE_KEYS).orEmpty()
        val labels = intent.getStringArrayListExtra(EXTRA_FREE_LABELS).orEmpty()
        val pad = (FREE_PAD_DP * resources.displayMetrics.density).toInt()
        fun freeText(text: String) = TextView(this).apply {
            this.text = text
            typeface = Typeface.SERIF
            textSize = FREE_SP
            setTextColor(getColor(R.color.campo_ink))
            setPadding(pad, pad, pad, pad)
        }
        binding.gateFreeEmpty.visibility = if (free.isEmpty()) View.VISIBLE else View.GONE
        binding.gateFreeScroll.visibility = if (free.isEmpty()) View.GONE else View.VISIBLE
        free.forEachIndexed { i, key ->
            if (i > 0) binding.gateFreeApps.addView(freeText(getString(R.string.k4cher_gate_free_separator)))
            binding.gateFreeApps.addView(
                freeText(labels.getOrNull(i).orEmpty()).apply {
                    setBackgroundResource(R.drawable.campo_row_press)
                    setOnClickListener { session.choose(key) }
                }
            )
        }
    }

    companion object {
        const val EXTRA_PACKAGE = "k4cher.package"
        const val EXTRA_LABEL = "k4cher.label"
        const val EXTRA_LEVEL = "k4cher.level"
        const val EXTRA_WAIT = "k4cher.wait"
        const val EXTRA_OPENS_TODAY = "k4cher.opens"
        const val EXTRA_FREE_KEYS = "k4cher.freeKeys"
        const val EXTRA_FREE_LABELS = "k4cher.freeLabels"
        const val EXTRA_CHOSEN = "k4cher.chosen"

        private const val STATE_REMAINING = "remaining"
        private const val TICK_MS = 1_000L
        private const val BREATH_MS = 4_000L
        private const val BREATH_MIN_SCALE = 0.8f
        private const val BREATH_MAX_SCALE = 1.05f
        private const val BREATH_MIN_ALPHA = 0.55f
        private const val READY = 0.9f
        private const val WAITING = 0.3f
        private const val FREE_SP = 20f
        private const val FREE_PAD_DP = 6f
        private const val MIN_REASON = 3
        private const val DIMMED = 0.45f
        private const val STAT_SP = 21f
        private const val GRANT_SP = 15f

        // An app key: "package/class/userSerial", as the launcher sends it.
        fun key(packageName: String, className: String, userSerial: Long): String =
            "$packageName/$className/$userSerial"
    }
}
