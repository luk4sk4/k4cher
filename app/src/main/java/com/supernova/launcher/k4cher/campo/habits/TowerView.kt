package com.supernova.launcher.k4cher.campo.habits

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.supernova.launcher.R

// k4cher CAMPO: a habit's streak as a "torre" (after BlockIt): one small
// block per day in a row, stacked a week high, each new week a column to
// the left of the last. Today's block, once done, is the brightest. No
// streak is one faint block, waiting. At most MAX_COLUMNS weeks are drawn;
// the number beside it says the rest.
class TowerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.campo_ink) }
    private val rect = RectF()
    private var streak = 0
    private var todayDone = false

    fun setStreak(days: Int, doneToday: Boolean) {
        if (days == streak && doneToday == todayDone) return
        val resized = shape(days) != shape(streak)
        streak = days
        todayDone = doneToday
        if (resized) requestLayout()
        invalidate()
    }

    // The columns and rows the blocks take: as big as the streak, so the
    // torre stands beside its number and a short one sits mid-row.
    private fun shape(days: Int): Pair<Int, Int> {
        val shown = days.coerceIn(1, PER_COLUMN * MAX_COLUMNS)
        return (shown + PER_COLUMN - 1) / PER_COLUMN to shown.coerceAtMost(PER_COLUMN)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val (columns, rows) = shape(streak)
        val width = (columns * (BLOCK_W_DP + GAP_DP) - GAP_DP) * density
        val height = (rows * (BLOCK_H_DP + GAP_DP) - GAP_DP) * density
        setMeasuredDimension(
            resolveSize(width.toInt(), widthMeasureSpec),
            resolveSize(height.toInt(), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = BLOCK_W_DP * density
        val h = BLOCK_H_DP * density
        val gap = GAP_DP * density
        val radius = RADIUS_DP * density
        val shown = streak.coerceAtMost(PER_COLUMN * MAX_COLUMNS)
        if (shown == 0) {
            paint.alpha = WAITING
            rect.set(width - w, height - h, width.toFloat(), height.toFloat())
            canvas.drawRoundRect(rect, radius, radius, paint)
            return
        }
        // Block 0 is the oldest day shown: bottom of the rightmost column.
        for (i in 0 until shown) {
            val column = i / PER_COLUMN
            val row = i % PER_COLUMN
            val right = width - column * (w + gap)
            val bottom = height - row * (h + gap)
            rect.set(right - w, bottom - h, right, bottom)
            val newest = i == shown - 1
            paint.alpha = if (newest && todayDone) TODAY else BLOCK
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }

    private companion object {
        const val PER_COLUMN = 7
        const val MAX_COLUMNS = 4
        const val BLOCK_W_DP = 9f
        const val BLOCK_H_DP = 3.5f
        const val GAP_DP = 2f
        const val RADIUS_DP = 1f
        const val TODAY = 255
        const val BLOCK = 150
        const val WAITING = 50
    }
}
