package com.supernova.launcher.k4cher.campo.reading

import android.app.Activity
import android.view.View
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.FieldDrawable
import kotlinx.coroutines.launch

// k4cher CAMPO: the gate offers reading before anything else (campo-pila.html,
// row 2). "Sigue con <título> · p. N" on a reading field when something is
// being read, and "o lee un poema (1 min)". Either one opens the reading
// and closes the gate without a result: the app asked for stays shut and
// no open is counted. The guard's cards offer the same, with their own
// way of closing ([onChosen]).
class GateReading(
    private val activity: ComponentActivity,
    root: View,
    private val onChosen: () -> Unit = {
        activity.setResult(Activity.RESULT_CANCELED)
        activity.finish()
    }
) {

    private val instead: View = root.findViewById(R.id.gateInstead)
    private val read: View = root.findViewById(R.id.gateRead)
    private val poem: TextView = root.findViewById(R.id.gateReadPoem)

    init {
        FieldDrawable.paint(read, R.color.campo_page_readings)
        if (Poems.all(activity).isNotEmpty()) {
            instead.visibility = View.VISIBLE
            poem.visibility = View.VISIBLE
            poem.setOnClickListener { choose { ReadingOpener.openPoem(activity) } }
        }
        activity.lifecycleScope.launch {
            Library.current(ReadingStore.get(activity).read().items)?.let(::show)
        }
    }

    private fun show(item: ReadingItem) {
        instead.visibility = View.VISIBLE
        read.visibility = View.VISIBLE
        read.findViewById<TextView>(R.id.gateReadTitle).text =
            activity.getString(R.string.k4cher_gate_read_continue, item.title)
        val page = item.pageCount.takeIf { it > 0 }?.let {
            activity.getString(R.string.k4cher_gate_read_page, AppFormat.number(activity, item.page + 1))
        }
        val meta = listOfNotNull(page, ReadingViews.percent(activity, item))
        read.findViewById<TextView>(R.id.gateReadMeta).apply {
            text = meta.joinToString(" · ")
            visibility = if (meta.isEmpty()) View.GONE else View.VISIBLE
        }
        ReadingViews.progress(read.findViewById(R.id.gateReadProgress), Library.progress(item))
        read.setOnClickListener { choose { ReadingOpener.open(activity, item) } }
    }

    private fun choose(open: () -> Unit) {
        open()
        onChosen()
    }
}
