package com.supernova.launcher.k4cher.guard

import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.supernova.launcher.R

// k4cher: a row of words to pick one from ("5 min · 15 min · 30 min"), in
// CAMPO's serif: the picked one underlined and whole, the others faded.
// Built once; pick() moves the mark.
class ChoiceRow<T>(
    private val row: LinearLayout,
    private val options: List<T>,
    labelOf: (T) -> String,
    private val onPick: (T) -> Unit
) {
    init {
        val context = row.context
        val density = context.resources.displayMetrics.density
        val pad = (PAD_DP * density).toInt()
        row.removeAllViews()
        options.forEach { option ->
            row.addView(
                TextView(context).apply {
                    text = labelOf(option)
                    typeface = Typeface.SERIF
                    textSize = TEXT_SP
                    setTextColor(context.getColor(R.color.campo_ink))
                    minHeight = (MIN_TOUCH_DP * density).toInt()
                    // A lone digit (the parachutes' 0 to 5) is still a whole target.
                    minWidth = (MIN_TOUCH_DP * density).toInt()
                    gravity = Gravity.CENTER
                    setPadding(pad, 0, pad, 0)
                    setOnClickListener {
                        mark(option)
                        onPick(option)
                    }
                },
                LinearLayout.LayoutParams(WRAP, WRAP)
            )
        }
    }

    // Marks [option] as picked without telling onPick.
    fun mark(option: T) {
        options.forEachIndexed { i, each ->
            val chip = row.getChildAt(i) as TextView
            val on = each == option
            chip.alpha = if (on) 1f else UNPICKED
            chip.setBackgroundResource(if (on) R.drawable.campo_underline else R.drawable.campo_row_press)
            chip.isSelected = on
        }
    }

    private companion object {
        const val TEXT_SP = 17f
        const val MIN_TOUCH_DP = 48f
        const val PAD_DP = 10f
        const val UNPICKED = 0.5f
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
