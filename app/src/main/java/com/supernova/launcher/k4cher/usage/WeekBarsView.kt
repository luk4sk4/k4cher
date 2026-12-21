package com.supernova.launcher.k4cher.usage

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoWarmth

// k4cher "uso": a week as seven bars, each a soft field of colour like
// CAMPO's (FieldDrawable's blur), today's in the home's rust and the others
// cool. Over each bar its amount, under it the day and an optional caption
// (an app's opens). Drawn by hand: one small view, no chart library.
class WeekBarsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // One day: its value (any unit), what is written over it, under it, and
    // the optional second line under that.
    data class Bar(val value: Long, val amount: String, val label: String, val caption: String? = null)

    private val density = resources.displayMetrics.density
    private val ink = context.getColor(R.color.campo_ink)
    private val fieldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = BlurMaskFilter(BLUR_DP * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        textAlign = Paint.Align.CENTER
        letterSpacing = LETTER_SPACING
    }
    private val rect = RectF()
    private val shape = Slot()
    private var bars: List<Bar> = emptyList()
    private var highlight = -1

    fun setBars(next: List<Bar>, highlighted: Int) {
        bars = next
        highlight = highlighted
        contentDescription = next.joinToString(", ") { "${it.label} ${it.amount}" }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wanted = (HEIGHT_DP * density).toInt()
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize(wanted, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (bars.isEmpty()) return
        val slot = width.toFloat() / bars.size
        val barWidth = minOf(slot * BAR_SHARE, MAX_BAR_DP * density)
        val top = AMOUNT_ROOM_DP * density
        val captions = bars.any { it.caption != null }
        val bottom = height - (LABEL_ROOM_DP + if (captions) CAPTION_ROOM_DP else 0f) * density
        val room = bottom - top
        val max = bars.maxOf { it.value }.coerceAtLeast(1L)
        bars.forEachIndexed { i, bar ->
            val center = slot * i + slot / 2f
            val today = i == highlight
            val tall = if (bar.value <= 0L) 0f else maxOf(MIN_BAR_DP * density, room * bar.value / max)
            shape.center = center
            shape.barWidth = barWidth
            shape.bottom = bottom
            shape.tall = tall
            drawField(canvas, shape, today)
            drawTexts(canvas, shape, bar, today)
        }
    }

    // Where one bar goes: its middle, width, foot and height, in px.
    private class Slot {
        var center = 0f
        var barWidth = 0f
        var bottom = 0f
        var tall = 0f

        val left: Float get() = center - barWidth / 2f
        val right: Float get() = center + barWidth / 2f
    }

    private fun drawField(canvas: Canvas, slot: Slot, today: Boolean) {
        val blur = BLUR_DP * density
        if (slot.tall <= 0f) {
            fieldPaint.color = ink
            fieldPaint.alpha = EMPTY_ALPHA
            rect.set(slot.left, slot.bottom - HAIRLINE_DP * density, slot.right, slot.bottom)
        } else {
            fieldPaint.color = if (today) CampoWarmth.RUST else CampoWarmth.COOL
            // The blur eats into the edges: the drawn shape is that much bigger.
            rect.set(slot.left, slot.bottom - slot.tall - blur, slot.right, slot.bottom + blur / 2f)
        }
        canvas.drawRoundRect(rect, CORNER_DP * density, CORNER_DP * density, fieldPaint)
    }

    private fun drawTexts(canvas: Canvas, slot: Slot, bar: Bar, today: Boolean) {
        val center = slot.center
        val bottom = slot.bottom
        val barTop = bottom - slot.tall
        textPaint.typeface = Typeface.DEFAULT
        textPaint.textSize = sp(AMOUNT_SP)
        textPaint.alpha = if (today) FULL else DIM
        if (bar.amount.isNotEmpty()) {
            canvas.drawText(bar.amount, center, barTop - GAP_DP * density * 2, textPaint)
        }
        textPaint.textSize = sp(LABEL_SP)
        textPaint.typeface = if (today) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val labelBase = bottom + (LABEL_ROOM_DP - GAP_DP * 2) * density
        canvas.drawText(bar.label.uppercase(), center, labelBase, textPaint)
        bar.caption?.let {
            textPaint.typeface = Typeface.SERIF
            textPaint.textSize = sp(CAPTION_SP)
            textPaint.alpha = if (today) FULL else DIM
            canvas.drawText(it, center, labelBase + CAPTION_ROOM_DP * density, textPaint)
        }
    }

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    private companion object {
        const val HEIGHT_DP = 168f
        const val AMOUNT_ROOM_DP = 22f
        const val LABEL_ROOM_DP = 24f
        const val CAPTION_ROOM_DP = 20f
        const val BAR_SHARE = 0.56f
        const val MAX_BAR_DP = 30f
        const val MIN_BAR_DP = 4f
        const val HAIRLINE_DP = 2f
        const val BLUR_DP = 3f
        const val CORNER_DP = 4f
        const val GAP_DP = 3f
        const val AMOUNT_SP = 10f
        const val LABEL_SP = 10f
        const val CAPTION_SP = 13f
        const val LETTER_SPACING = 0.08f
        const val FULL = 255
        const val DIM = 170
        const val EMPTY_ALPHA = 46
    }
}
