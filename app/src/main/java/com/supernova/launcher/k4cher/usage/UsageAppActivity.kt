package com.supernova.launcher.k4cher.usage

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ActivityK4cherUsageAppBinding
import com.supernova.launcher.k4cher.CensorLevel
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.campo.CampoGlyphs
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.k4cher.campo.reading.ReadingViews
import com.supernova.launcher.k4cher.guard.ChoiceRow
import com.supernova.launcher.k4cher.guard.GuardLock
import com.supernova.launcher.k4cher.guard.GuardStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// k4cher uso: one app. Today's time and opens, a session or rest the guard
// has running on it, its last seven days with the opens under each bar,
// and its level (libre, media, censurada), changed here as from its menu.
class UsageAppActivity : FragmentActivity() {

    private lateinit var binding: ActivityK4cherUsageAppBinding
    private val focus by lazy { FocusStore.get(this) }
    private val packageNameShown by lazy { intent.getStringExtra(EXTRA_PACKAGE).orEmpty() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(R.color.campo_bg)
        binding = ActivityK4cherUsageAppBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ReadingViews.insetScroll(binding.usageAppScroll)
        FieldDrawable.paint(binding.usageAppToday, R.color.campo_page_home)
        FieldDrawable.paint(binding.usageAppWeekField, R.color.campo_page_calendar)
        FieldDrawable.paint(binding.usageAppLevelField, R.color.campo_page_widgets)
        levels()
        lifecycleScope.launch { render() }
    }

    private fun levels() {
        val choices = listOf(CensorLevel.FREE, CensorLevel.HALF, CensorLevel.CENSORED)
        lateinit var row: ChoiceRow<CensorLevel>
        row = ChoiceRow(binding.usageAppLevels, choices, ::levelName) { level ->
            if (GuardLock.refusesLevel(this, listOf(packageNameShown), level)) {
                row.mark(focus.levelOf(packageNameShown))
            } else {
                focus.setLevel(listOf(packageNameShown), level)
                binding.usageAppLevelWhy.text = levelWhy(level)
            }
        }
        val level = focus.levelOf(packageNameShown)
        row.mark(level)
        binding.usageAppLevelWhy.text = levelWhy(level)
    }

    private fun levelName(level: CensorLevel): String = getString(
        when (level) {
            CensorLevel.FREE -> R.string.k4cher_usage_level_free
            CensorLevel.HALF -> R.string.k4cher_usage_level_half
            CensorLevel.CENSORED -> R.string.k4cher_usage_level_censored
        }
    )

    private fun levelWhy(level: CensorLevel): String = getString(
        when (level) {
            CensorLevel.FREE -> R.string.k4cher_level_free_desc
            CensorLevel.HALF -> R.string.k4cher_level_half_desc
            CensorLevel.CENSORED -> R.string.k4cher_level_censored_desc
        }
    )

    private suspend fun render() {
        val week = UsageTexts.week(this)
        val app = week?.apps?.get(packageNameShown)
        if (week == null || app == null) {
            finish()
            return
        }
        binding.usageAppName.text = app.label
        val glyph = withContext(Dispatchers.IO) { CampoGlyphs.load(this@UsageAppActivity, app) }
        val side = (GLYPH_DP * resources.displayMetrics.density).toInt()
        glyph?.setBounds(0, 0, side, side)
        binding.usageAppName.setCompoundDrawablesRelative(glyph, null, null, null)
        val millis = week.today.millis[packageNameShown] ?: 0L
        binding.usageAppTotal.text = UsageTexts.duration(this, millis)
        val opens = week.today.opens[packageNameShown] ?: 0
        binding.usageAppOpens.text = getString(R.string.k4cher_usage_opened, UsageTexts.opens(this, opens))
        renderGuard()
        val today = week.today.date
        val bars = week.days.map { day ->
            val ms = day.millis[packageNameShown] ?: 0L
            val opened = day.opens[packageNameShown] ?: 0
            WeekBarsView.Bar(
                ms, UsageTexts.short(this, ms), UsageTexts.weekday(this, day.date, today),
                caption = if (opened > 0) AppFormat.number(this, opened) else EMPTY_CAPTION
            )
        }
        binding.usageAppWeek.setBars(bars, bars.lastIndex)
    }

    // A session running ("sesión hasta las 18:30") or a rest after one.
    private fun renderGuard() {
        val state = GuardStore.get(this).current()
        val now = System.currentTimeMillis()
        val session = state.sessions[packageNameShown]?.takeIf { it > now }
        val rest = state.cooldowns[packageNameShown]?.takeIf { it > now }
        val line = when {
            session != null -> getString(R.string.k4cher_usage_session_until, AppFormat.time(this, session))
            rest != null -> getString(R.string.k4cher_usage_rest_until, AppFormat.time(this, rest))
            else -> null
        }
        binding.usageAppGuard.text = line
        binding.usageAppGuard.visibility = if (line == null) View.GONE else View.VISIBLE
    }

    companion object {
        private const val EXTRA_PACKAGE = "k4cher_usage_package"
        private const val EMPTY_CAPTION = "·"
        private const val GLYPH_DP = 34f

        fun open(context: Context, packageName: String) {
            context.startActivity(Intent(context, UsageAppActivity::class.java).putExtra(EXTRA_PACKAGE, packageName))
        }
    }
}
