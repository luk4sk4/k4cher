package com.supernova.launcher.k4cher.campo

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs

// k4cher CAMPO: the page dots, one small soft bar per page in that page's
// colour. The one in view is wider and full; the others are dimmed. Follows
// the pager's offset, so the bars grow and shrink as a page slides in.
class CampoDots @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = BlurMaskFilter(BLUR_DP * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val bar = RectF()
    private var colors = IntArray(0)
    private var widths = FloatArray(0)
    private var position = 0f

    fun setColors(next: IntArray) {
        colors = next
        widths = FloatArray(next.size)
        invalidate()
    }

    // The page in view, fractional while one slides in.
    fun setPosition(next: Float) {
        position = next
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (colors.isEmpty()) return
        val gap = GAP_DP * density
        for (i in widths.indices) widths[i] = width(i)
        val total = widths.sum() + gap * (colors.size - 1)
        var x = (width - total) / 2f
        val height = HEIGHT_DP * density
        val top = (this.height - height) / 2f
        colors.forEachIndexed { i, color ->
            val near = (1f - abs(position - i)).coerceIn(0f, 1f)
            paint.color = color
            paint.alpha = (OPAQUE * (DIM + (1f - DIM) * near)).toInt()
            bar.set(x, top, x + widths[i], top + height)
            canvas.drawRoundRect(bar, CORNER_DP * density, CORNER_DP * density, paint)
            x += widths[i] + gap
        }
    }

    private fun width(index: Int): Float {
        val near = (1f - abs(position - index)).coerceIn(0f, 1f)
        return (WIDTH_DP + (ACTIVE_WIDTH_DP - WIDTH_DP) * near) * density
    }

    private companion object {
        const val WIDTH_DP = 14f
        const val ACTIVE_WIDTH_DP = 26f
        const val HEIGHT_DP = 5f
        const val GAP_DP = 6f
        const val CORNER_DP = 2f
        const val BLUR_DP = 0.6f
        const val DIM = 0.45f
        const val OPAQUE = 255
    }
}
