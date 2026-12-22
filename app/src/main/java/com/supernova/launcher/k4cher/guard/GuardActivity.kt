package com.supernova.launcher.k4cher.guard

import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ActivityK4cherGuardBinding
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.campo.CampoDialogs
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.k4cher.extras.K4cherAdmin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

// k4cher: the guard's card over an app the accessibility service caught.
// During a focus or a schedule (BlockIt's lockout): until when, and a
// paracaÃ­das to get out early, from the day's stock. At a session's end
// (Defang's end card): how long today, "salir", and "alargar" once a day.
// Over Settings' device admin screens while uninstall protection holds
// (Protection): the same block card, saying the protection stays.
// Leaving, by the word or by back, always goes home. A blocked app stays
// under its card; one whose session ended is closed already (SessionEnd).
class GuardActivity : ComponentActivity() {

    private lateinit var binding: ActivityK4cherGuardBinding
    private val store by lazy { GuardStore.get(this) }
    private val appPackage by lazy { intent.getStringExtra(EXTRA_PACKAGE).orEmpty() }
    private val label by lazy { GateIntents.label(this, appPackage) }
    private val end by lazy { intent.getBooleanExtra(EXTRA_END, false) }
    private val protect by lazy { intent.getBooleanExtra(EXTRA_PROTECT, false) }
    private var extension: GuardExtension? = null
    private var painted = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(R.color.campo_bg)
        binding = ActivityK4cherGuardBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyInsets()
        if (end) FieldDrawable.paint(binding.guardField, R.color.campo_gate_censored)
        binding.guardLeave.setOnClickListener { leave() }
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = leave()
            }
        )
        if (end) extension = GuardExtension(this, binding, appPackage, label) {
            SessionEnd.reopen(this, appPackage)
            finish()
        }
        if (!protect) com.supernova.launcher.k4cher.campo.reading.GateReading(this, binding.root) { close() }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { store.state.collect { render() } }
                // A focus or stretch also ends by the clock, with nothing stored changing.
                while (true) {
                    delay(RECHECK_MS)
                    render()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        GuardCover.showing = true
    }

    override fun onStop() {
        GuardCover.showing = false
        super.onStop()
    }

    private fun render() {
        if (end) {
            extension?.render()
            return
        }
        val block = blockNow()
        if (block == null) {
            // The focus or stretch is over (or a paracaÃ­das was used): the app is free again.
            finish()
        } else {
            renderBlock(block)
        }
    }

    private fun blockNow(): Block? {
        // Over a device admin screen: free again once the admin is off or
        // the focus is over (a paracaídas, the clock).
        if (protect) {
            return GuardPolicy.activeBlocks(store.current(), ZonedDateTime.now())
                .firstOrNull()?.takeIf { K4cherAdmin.isActive(this) }
        }
        val verdict = GuardPolicy.decide(
            appPackage, FocusStore.get(this).levelOf(appPackage), false, store.current(), ZonedDateTime.now()
        )
        return (verdict as? Verdict.Blocked)?.block
    }

    private fun renderBlock(block: Block) {
        // A focus on para hoy's green, a schedule on the calendar's blue.
        val field = if (block.isFocus) R.color.campo_page_tasks else R.color.campo_page_calendar
        if (field != painted) FieldDrawable.paint(binding.guardField, field)
        painted = field
        binding.guardKind.text = if (block.isFocus) getString(R.string.k4cher_guard_focus_kind) else block.name
        binding.guardUntil.text = AppFormat.time(this, block.untilMs)
        binding.guardUntilHint.setText(
            if (block.isFocus) R.string.k4cher_guard_focus_ends else R.string.k4cher_guard_schedule_ends
        )
        binding.guardHeadline.text = when {
            protect -> getString(R.string.k4cher_protect_card_head)
            block.isFocus -> getString(R.string.k4cher_guard_not_packed, label)
            else -> getString(R.string.k4cher_guard_schedule_free)
        }
        binding.guardDetail.text = when {
            protect -> getString(R.string.k4cher_protect_card)
            block.isFocus -> getString(R.string.k4cher_guard_maleta_opens)
            else -> getString(R.string.k4cher_guard_schedule_not_free, label)
        }
        val left = store.current().parachutesLeft(GuardStore.today())
        GuardLinks.render(
            binding.guardOn,
            if (left > 0) resources.getQuantityString(R.plurals.k4cher_guard_parachute, left, left) else null,
            getString(R.string.k4cher_guard_parachute_none)
        ) { confirmParachute(block, left) }
    }

    private fun confirmParachute(block: Block, left: Int) {
        CampoDialogs.builder(this)
            .setTitle(R.string.k4cher_guard_parachute_title)
            .setMessage(getString(if (block.isFocus) PARACHUTE_FOCUS else PARACHUTE_SCHEDULE, left - 1))
            .setPositiveButton(R.string.k4cher_guard_parachute_use) { _, _ ->
                store.update { GuardPolicy.useParachute(it, block, GuardStore.today()) }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun leave() {
        GateIntents.home(this)
        close()
    }

    // Reading chosen instead, or home: a session that ended is settled
    // either way.
    private fun close() {
        if (end) store.update { GuardPolicy.endSession(it, appPackage, System.currentTimeMillis()) }
        finish()
    }

    private fun applyInsets() {
        val content = binding.guardContent
        val top = content.paddingTop
        val bottom = content.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(content) { view: View, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(view.paddingLeft, top + bars.top, view.paddingRight, bottom + bars.bottom)
            insets
        }
    }

    companion object {
        const val EXTRA_PACKAGE = "k4cher.guard.package"
        const val EXTRA_END = "k4cher.guard.end"
        const val EXTRA_PROTECT = "k4cher.guard.protect"
        private val PARACHUTE_FOCUS = R.string.k4cher_guard_parachute_focus
        private val PARACHUTE_SCHEDULE = R.string.k4cher_guard_parachute_schedule
        private const val RECHECK_MS = 15_000L
    }
}
