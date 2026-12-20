package com.supernova.launcher.k4cher.campo.reading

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
import com.supernova.launcher.R
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

// k4cher CAMPO: the home's "sigues en: Ficciones · 34 %" under the next
// event, gone while nothing is being read. A tap opens it where it was left.
internal class HomeReadingLine(private val activity: ComponentActivity, root: View) {

    private val line: TextView = root.findViewById(R.id.campoReading)

    init {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                ReadingStore.get(activity).snapshot.filterNotNull().collect { render(Library.current(it.items)) }
            }
        }
    }

    private fun render(item: ReadingItem?) {
        line.visibility = if (item == null) View.GONE else View.VISIBLE
        if (item == null) return
        val value = listOfNotNull(item.title, ReadingViews.percent(activity, item)).joinToString(" · ")
        val text = activity.getString(R.string.k4cher_reading_home, value)
        line.text = SpannableString(text).apply {
            val at = text.indexOf(value)
            if (at >= 0) setSpan(StyleSpan(Typeface.ITALIC), at, at + value.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        line.setOnClickListener { ReadingOpener.open(activity, item) }
    }
}
