package com.supernova.launcher.k4cher.usage

import android.view.View
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.UsageReader
import com.supernova.launcher.k4cher.campo.reading.ReadingStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

// k4cher CAMPO: INICIO's small "uso · 2 h 14 min" under the focus line,
// today's time on screen as the uso screen counts it (the same apps, read
// the same way). A tap opens that screen; without usage access it says
// just "uso" and goes there too, to ask for it.
class HomeUsageLine(private val activity: ComponentActivity, root: View) {

    private val line: TextView = root.findViewById(R.id.campoUsage)

    init {
        line.setOnClickListener { UsageActivity.open(activity) }
    }

    // Read on every return home, as the clock field's warmth is.
    fun refresh() {
        activity.lifecycleScope.launch {
            val total = withContext(Dispatchers.IO) {
                val apps = UsageReader.launchableApps(activity)
                val today = UsageReader.days(activity, apps.keys, 1)?.lastOrNull() ?: return@withContext null
                today.totalMillis + ReadingStore.get(activity).read().day.on(LocalDate.now())
            }
            line.text = if (total == null) {
                activity.getString(R.string.k4cher_usage_home_off)
            } else {
                activity.getString(R.string.k4cher_usage_home, UsageTexts.duration(activity, total))
            }
        }
    }
}
