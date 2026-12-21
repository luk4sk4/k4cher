package com.supernova.launcher.k4cher.usage

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ActivityK4cherUsageBinding
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.UsageReader
import com.supernova.launcher.k4cher.campo.CampoGlyphs
import com.supernova.launcher.k4cher.campo.CampoStore
import com.supernova.launcher.k4cher.campo.CampoWarmth
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.k4cher.campo.reading.ReadingViews
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// k4cher: uso del móvil, reached from INICIO's "uso" and from the drawer's
// search. Today (the total, the unlocks, time read against time in
// censored apps), the last seven days as bars, and today's apps by time,
// each opening its own week (UsageAppActivity). Read again each time it
// comes back, so a level changed there shows here.
class UsageActivity : FragmentActivity() {

    private lateinit var binding: ActivityK4cherUsageBinding
    private val density by lazy { resources.displayMetrics.density }
    private val todayField by lazy { FieldDrawable(BLUR_DP * density, CORNER_DP * density) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(R.color.campo_bg)
        binding = ActivityK4cherUsageBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ReadingViews.insetScroll(binding.usageScroll)
        todayField.setColors(CampoWarmth.gradient(0f), CampoWarmth.STOPS)
        binding.usageToday.background = todayField
        FieldDrawable.paint(binding.usageWeekField, R.color.campo_page_calendar)
        FieldDrawable.paint(binding.usageAppsField, R.color.campo_page_readings)
        binding.usageAccess.setOnClickListener { UsageReader.openAccessSettings(this) }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { render(UsageTexts.week(this@UsageActivity)) }
    }

    private suspend fun render(week: UsageTexts.Week?) {
        val granted = week != null
        listOf(binding.usageUnlocks, binding.usageReading, binding.usageCensored, binding.usageWeekField)
            .forEach { it.visibility = if (granted) View.VISIBLE else View.GONE }
        binding.usageAppsField.visibility = if (granted) View.VISIBLE else View.GONE
        binding.usageAccess.visibility = if (granted) View.GONE else View.VISIBLE
        if (week == null) {
            binding.usageTotal.text = getString(R.string.k4cher_usage_no_access)
            binding.usageTotal.textSize = NO_ACCESS_SP
            return
        }
        renderToday(week)
        renderWeek(week)
        renderApps(week)
    }

    private fun renderToday(week: UsageTexts.Week) {
        val focus = FocusStore.get(this)
        val totals = UsageFigures.totals(
            week.today, week.ownReadingToday, CampoStore.get(this)::isReadingApp, focus::levelOf
        )
        binding.usageTotal.textSize = TOTAL_SP
        binding.usageTotal.text = UsageTexts.duration(this, totals.screenMs)
        binding.usageUnlocks.text = resources.getQuantityString(
            R.plurals.k4cher_usage_unlocks, week.today.unlocks, AppFormat.number(this, week.today.unlocks)
        )
        binding.usageReading.text =
            getString(R.string.k4cher_usage_reading, UsageTexts.duration(this, totals.readingMs))
        binding.usageCensored.text =
            getString(R.string.k4cher_usage_censored, UsageTexts.duration(this, totals.censoredMs))
        val warmth = CampoWarmth.fraction(totals.censoredMs, totals.readingMs)
        todayField.animateTo(CampoWarmth.gradient(warmth), CampoWarmth.STOPS)
    }

    private fun renderWeek(week: UsageTexts.Week) {
        val today = week.today.date
        // Today's bar holds k4cher's own reader too, as the total above does.
        val bars = week.days.map { day ->
            val ms = day.totalMillis + if (day.date == today) week.ownReadingToday else 0L
            WeekBarsView.Bar(ms, UsageTexts.short(this, ms), UsageTexts.weekday(this, day.date, today))
        }
        binding.usageWeek.setBars(bars, bars.lastIndex)
        // Only the days the phone recorded, today left out while it runs.
        val past = week.days.dropLast(1).filter { it.recorded }
        binding.usageAverage.visibility = if (past.isEmpty()) View.GONE else View.VISIBLE
        if (past.isNotEmpty()) {
            val average = past.sumOf { it.totalMillis } / past.size
            binding.usageAverage.text = getString(R.string.k4cher_usage_average, UsageTexts.duration(this, average))
        }
    }

    private suspend fun renderApps(week: UsageTexts.Week) {
        val lines = UsageFigures.top(week.today, TOP_APPS).filter { it.packageName in week.apps }
        binding.usageAppsEmpty.visibility = if (lines.isEmpty()) View.VISIBLE else View.GONE
        binding.usageAppsHint.visibility = if (lines.isEmpty()) View.GONE else View.VISIBLE
        val glyphs = withContext(Dispatchers.IO) {
            lines.associate { line ->
                line.packageName to week.apps[line.packageName]?.let { CampoGlyphs.load(this@UsageActivity, it) }
            }
        }
        binding.usageApps.removeAllViews()
        val inflater = LayoutInflater.from(this)
        lines.forEach { line ->
            val row = inflater.inflate(R.layout.view_k4cher_usage_app_row, binding.usageApps, false)
            val app = week.apps.getValue(line.packageName)
            row.findViewById<ImageView>(R.id.usageRowIcon).setImageDrawable(glyphs[line.packageName])
            row.findViewById<TextView>(R.id.usageRowName).text = app.label
            val millis = week.today.millis[line.packageName] ?: 0L
            val amount = UsageTexts.duration(this, millis)
            row.findViewById<TextView>(R.id.usageRowAmount).text =
                getString(R.string.k4cher_usage_row, amount, UsageTexts.opens(this, line.opens))
            row.setOnClickListener { UsageAppActivity.open(this, line.packageName) }
            binding.usageApps.addView(row)
        }
    }

    companion object {
        private const val TOP_APPS = 10
        private const val BLUR_DP = 6f
        private const val CORNER_DP = 6f
        private const val TOTAL_SP = 40f
        private const val NO_ACCESS_SP = 20f

        fun open(context: Context) {
            val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            context.startActivity(Intent(context, UsageActivity::class.java).addFlags(flags))
        }
    }
}
