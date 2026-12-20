package com.supernova.launcher.k4cher.campo.reading

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R

// k4cher CAMPO lecturas: the small pieces the page, the home line and the
// gate share: a progress hairline, a document's description, and a row.
internal object ReadingViews {

    private const val ROW_SP = 17f
    private const val ROW_PAD_DP = 5f
    private const val DIM = 0.6f
    private const val FRAME_PAD_DP = 22f

    // [bar] is a view_campo_progress; gone when the progress is unknown.
    fun progress(bar: View, fraction: Float?) {
        bar.visibility = if (fraction == null) View.GONE else View.VISIBLE
        if (fraction == null) return
        weight(bar.findViewById(R.id.progressDone), fraction)
        weight(bar.findViewById(R.id.progressLeft), 1f - fraction)
        bar.requestLayout()
    }

    private fun weight(view: View, value: Float) {
        (view.layoutParams as LinearLayout.LayoutParams).weight = value
    }

    fun percent(context: Context, item: ReadingItem): String? =
        Library.percent(item)?.let { context.getString(R.string.k4cher_reading_percent, AppFormat.number(context, it)) }

    // "pdf · p. 112 de 330", or "epub" when the page can't be told.
    fun meta(context: Context, item: ReadingItem): String {
        val kind = context.getString(if (item.isPdf) R.string.k4cher_reading_pdf else R.string.k4cher_reading_epub)
        if (item.pageCount <= 0) return kind
        val page = context.getString(
            R.string.k4cher_reading_page_of,
            AppFormat.number(context, item.page + 1),
            AppFormat.number(context, item.pageCount)
        )
        return "$kind · $page"
    }

    // "ORB-SLAM3 · pdf · 12 %" in a list.
    fun shelfLine(context: Context, item: ReadingItem): String {
        val kind = context.getString(if (item.isPdf) R.string.k4cher_reading_pdf else R.string.k4cher_reading_epub)
        return listOfNotNull(item.title, kind, percent(context, item)).joinToString(" · ")
    }

    // A line of serif text to tap and hold; the first of a list in full
    // ink, the rest softer, as in the design.
    fun row(context: Context, text: String, dim: Boolean, onClick: () -> Unit, onHold: (View) -> Unit): TextView {
        val pad = (ROW_PAD_DP * context.resources.displayMetrics.density).toInt()
        return TextView(context).apply {
            this.text = text
            typeface = Typeface.SERIF
            textSize = ROW_SP
            setTextColor(context.getColor(R.color.campo_ink))
            alpha = if (dim) DIM else 1f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, pad, 0, pad)
            setBackgroundResource(android.R.drawable.list_selector_background)
            setOnClickListener { onClick() }
            setOnLongClickListener {
                onHold(it)
                true
            }
        }
    }

    // A one-line text field for a dialog, set in from its edges; [address]
    // for one typed like a web address (no autocorrect, no capitals).
    fun field(context: Context, text: String, hint: String?, address: Boolean = false): EditText =
        EditText(context).apply {
            setText(text)
            this.hint = hint
            isSingleLine = true
            if (address) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSelection(text.length)
        }

    fun framed(field: EditText): View = FrameLayout(field.context).apply {
        val pad = (FRAME_PAD_DP * field.resources.displayMetrics.density).toInt()
        setPadding(pad, pad / 2, pad, 0)
        addView(field)
    }

    // Keeps a full-screen reading scroll clear of the system bars: the status
    // bar as a margin, so text never scrolls under it, and the navigation bar
    // as extra padding, so the last line can rise above it.
    fun insetScroll(scroll: View) {
        val bottom = scroll.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = bars.top }
            view.updatePadding(bottom = bottom + bars.bottom)
            insets
        }
    }
}
