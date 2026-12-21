package com.supernova.launcher.k4cher.extras

import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.ui.Sheets

// k4cher extras: the CAMPO sheet the three extras share, on the widgets
// page's colour: a title, what it does, lines to tap and a last note.
// [render] draws it again on every change and on each return to the
// screen (a permission or the admin may have changed in Settings);
// [onClosed] lets the line that opened it say where it stands now.
class ExtraSheet(
    private val activity: FragmentActivity,
    @StringRes title: Int,
    @StringRes body: Int,
    private val onClosed: () -> Unit = {}
) {
    val dialog = Sheets.open(activity)
    val view: View = LayoutInflater.from(activity)
        .inflate(R.layout.view_k4cher_extra_sheet, FrameLayout(activity), false)
    val rows: LinearLayout = view.findViewById(R.id.extraRows)
    val noteLabel: TextView = view.findViewById(R.id.extraNoteLabel)
    val note: TextView = view.findViewById(R.id.extraNote)
    val noteAction: TextView = view.findViewById(R.id.extraNoteAction)
    var render: () -> Unit = {}
    var onDismiss: () -> Unit = {}

    private val onResume = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) render()
    }

    init {
        view.findViewById<TextView>(R.id.extraTitle).setText(title)
        view.findViewById<TextView>(R.id.extraBody).setText(body)
        dialog.setContentView(view)
        dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.background = null
        dialog.window?.navigationBarColor = activity.getColor(R.color.campo_page_widgets)
        FieldDrawable.paint(view, R.color.campo_page_widgets, blurDp = BLUR_DP, cornerDp = CORNER_DP)
        activity.lifecycle.addObserver(onResume)
        dialog.setOnDismissListener {
            activity.lifecycle.removeObserver(onResume)
            onDismiss()
            onClosed()
        }
    }

    fun show() {
        render()
        dialog.show()
    }

    // A line to tap, added under the others.
    fun row(onClick: () -> Unit): TextView {
        val line = LayoutInflater.from(activity).inflate(R.layout.view_k4cher_extra_row, rows, false) as TextView
        line.setOnClickListener {
            onClick()
            render()
        }
        rows.addView(line)
        return line
    }

    // The last note, or none: [label] over [text], and a word to tap.
    fun note(@StringRes label: Int?, text: CharSequence?, @StringRes action: Int? = null, onAction: () -> Unit = {}) {
        noteLabel.visibility = if (label != null) View.VISIBLE else View.GONE
        label?.let(noteLabel::setText)
        note.visibility = if (text != null) View.VISIBLE else View.GONE
        note.text = text
        noteAction.visibility = if (action != null) View.VISIBLE else View.GONE
        action?.let(noteAction::setText)
        noteAction.setOnClickListener { onAction() }
    }

    private companion object {
        const val BLUR_DP = 2f
        const val CORNER_DP = 24f
    }
}
