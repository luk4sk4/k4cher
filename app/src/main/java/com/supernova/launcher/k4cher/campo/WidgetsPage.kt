package com.supernova.launcher.k4cher.campo

import android.appwidget.AppWidgetHostView
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.centralita.CentralitaActivity
import com.supernova.launcher.k4cher.campo.centralita.CentralitaStore
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// k4cher CAMPO: "aparatos", the widgets page, two right of INICIO. The
// widgets kept in CampoStore one under another, each in a muted frame and
// drawn at a third of its colour so it doesn't shout. The launcher hosts
// them (WidgetController, as for the feed's widget cards); "+ añadir
// widget" runs its picker and a long press offers Quitar, which gives the
// widget's id back. Last, the way to the Centralita's screen.
internal class WidgetsPage(
    private val activity: ComponentActivity,
    val view: View,
    private val host: CampoHome.Host
) {
    private val density = activity.resources.displayMetrics.density
    private val list: LinearLayout = view.findViewById(R.id.campoWidgetsList)
    private val store = CampoStore.get(activity)
    private var shown: List<Int>? = null
    private val muted = Paint().apply {
        colorFilter = ColorMatrixColorFilter(
            ColorMatrix().apply {
                setSaturation(SATURATION)
                postConcat(ColorMatrix().apply { setScale(BRIGHTNESS, BRIGHTNESS, BRIGHTNESS, 1f) })
            }
        )
    }

    init {
        FieldDrawable.paint(view.findViewById(R.id.campoWidgetsField), R.color.campo_page_widgets)
        view.findViewById<View>(R.id.campoWidgetsAdd).setOnClickListener { host.addWidget() }
        val centralita = view.findViewById<TextView>(R.id.campoWidgetsCentralita)
        centralita.setOnClickListener { CentralitaActivity.open(activity) }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    CentralitaStore.get(activity).state.filterNotNull().map { it.status }.distinctUntilChanged()
                        .collect { centralita.setText(entryText(it)) }
                }
                store.snapshot.filterNotNull().map { it.widgets }.distinctUntilChanged().collect(::render)
            }
        }
    }

    private fun entryText(status: CentralitaStore.Status): Int = when (status) {
        CentralitaStore.Status.PAIRED -> R.string.k4cher_centralita_entry_paired
        CentralitaStore.Status.PENDING -> R.string.k4cher_centralita_entry_pending
        else -> R.string.k4cher_centralita_entry_unpaired
    }

    private fun render(ids: List<Int>) {
        if (ids == shown) return
        shown = ids
        list.removeAllViews()
        ids.forEach { id -> host.widgetView(id)?.let { list.addView(frame(id, it)) } }
    }

    private fun frame(appWidgetId: Int, widget: View): View {
        (widget.parent as? ViewGroup)?.removeView(widget)
        val info = (widget as? AppWidgetHostView)?.appWidgetInfo
        val height = maxOf(info?.minHeight ?: 0, (MIN_HEIGHT_DP * density).toInt())
        val tint = FrameLayout(activity).apply {
            setLayerType(View.LAYER_TYPE_HARDWARE, muted)
            addView(widget, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, height))
        }
        val remove = View.OnLongClickListener { anchor ->
            showMenu(anchor, appWidgetId)
            true
        }
        widget.setOnLongClickListener(remove)
        return FrameLayout(activity).apply {
            setBackgroundResource(R.drawable.campo_widget_frame)
            val pad = (PAD_DP * density).toInt()
            setPadding(pad, pad, pad, pad)
            setOnLongClickListener(remove)
            addView(tint)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (GAP_DP * density).toInt() }
        }
    }

    private fun showMenu(anchor: View, appWidgetId: Int) {
        PopupMenu(activity, anchor).apply {
            menu.add(R.string.k4cher_campo_widget_remove).setOnMenuItemClickListener {
                store.removeWidget(appWidgetId)
                host.releaseWidget(appWidgetId)
                true
            }
            show()
        }
    }

    private companion object {
        const val SATURATION = 0.35f
        const val BRIGHTNESS = 0.92f
        const val MIN_HEIGHT_DP = 96f
        const val PAD_DP = 12f
        const val GAP_DP = 14f
    }
}
