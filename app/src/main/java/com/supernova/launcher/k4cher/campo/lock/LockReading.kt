package com.supernova.launcher.k4cher.campo.lock

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.k4cher.campo.reading.Library
import com.supernova.launcher.k4cher.campo.reading.Poems
import com.supernova.launcher.k4cher.campo.reading.ReadingItem
import com.supernova.launcher.k4cher.campo.reading.ReadingOpener
import com.supernova.launcher.k4cher.campo.reading.ReadingStore
import com.supernova.launcher.k4cher.campo.reading.ReadingViews
import kotlinx.coroutines.launch

// k4cher CAMPO lock screen: reading, a tap from the lock. "sigue con
// <título> · p. N" when something is being read, and "o lee un poema".
// [unlockThen] asks for the unlock (PIN, fingerprint) first; only then
// does the reader open.
internal class LockReading(
    private val activity: ComponentActivity,
    root: View,
    private val unlockThen: (() -> Unit) -> Unit
) {
    private val field: View = root.findViewById(R.id.lockRead)
    private val next: TextView = root.findViewById(R.id.lockReadContinue)
    private val poem: TextView = root.findViewById(R.id.lockReadPoem)

    init {
        FieldDrawable.paint(field, R.color.campo_page_readings)
        if (Poems.all(activity).isNotEmpty()) {
            field.visibility = View.VISIBLE
            poem.visibility = View.VISIBLE
            poem.setOnClickListener { unlockThen { ReadingOpener.openPoem(activity) } }
        }
        activity.lifecycleScope.launch {
            Library.current(ReadingStore.get(activity).read().items)?.let(::show)
        }
    }

    private fun show(item: ReadingItem) {
        val page = item.pageCount.takeIf { it > 0 }?.let {
            activity.getString(R.string.k4cher_gate_read_page, AppFormat.number(activity, item.page + 1))
        } ?: ReadingViews.percent(activity, item)
        val value = listOfNotNull(item.title, page).joinToString(" · ")
        val text = activity.getString(R.string.k4cher_lock_continue, value)
        next.text = SpannableString(text).apply {
            val at = text.indexOf(value)
            if (at >= 0) setSpan(StyleSpan(Typeface.ITALIC), at, at + value.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        field.visibility = View.VISIBLE
        next.visibility = View.VISIBLE
        next.setOnClickListener { unlockThen { ReadingOpener.open(activity, item) } }
    }
}
