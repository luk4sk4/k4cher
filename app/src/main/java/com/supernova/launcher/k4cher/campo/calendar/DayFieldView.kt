package com.supernova.launcher.k4cher.campo.calendar

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.withClip
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.FieldDrawable
import java.time.LocalTime
import kotlin.math.max

// k4cher CAMPO: the chosen day as a vertical field of hours. Hour marks down
// the left, each timed event as a soft band of colour placed by its time
// (side by side where they overlap), its title and place inside, and on
// today a glowing line at the time it is now, moved on every minute. A tap
// on a band reports that event.
class DayFieldView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val painter = DayFieldPainter(context)
    private var pressed: DayEvent? = null
    private val minuteTick = object : Runnable {
        override fun run() {
            invalidate()
            postDelayed(this, MINUTE_MS)
        }
    }

    var onEventTap: ((DayEvent) -> Unit)? = null

    // The day's timed events and their stretches; [today] draws the now line.
    fun show(timed: List<Pair<DayEvent, DayLayout.Span>>, today: Boolean) {
        painter.hours = DayLayout.hours(timed.map { it.second })
        painter.placed = DayLayout.place(timed)
        painter.showNow = today
        contentDescription = timed.joinToString(", ") { it.first.title }
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postDelayed(minuteTick, MINUTE_MS)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(minuteTick)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = painter.resize(w, h)

    override fun onDraw(canvas: Canvas) = painter.draw(canvas)

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = painter.eventAt(event.x, event.y)
                return pressed != null
            }
            MotionEvent.ACTION_UP -> {
                val tapped = pressed
                pressed = null
                if (tapped != null) {
                    performClick()
                    onEventTap?.invoke(tapped)
                }
            }
            MotionEvent.ACTION_CANCEL -> pressed = null
            else -> Unit
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private companion object {
        const val MINUTE_MS = 60_000L
    }
}

// What DayFieldView draws, and where its bands are.
private class DayFieldPainter(private val context: Context) {

    private val density = context.resources.displayMetrics.density
    private val ink = context.getColor(R.color.campo_ink)
    private val field = FieldDrawable(FIELD_BLUR_DP * density, CORNER_DP * density).apply {
        setColors(intArrayOf(context.getColor(R.color.campo_page_calendar)))
    }
    private val palette = intArrayOf(
        context.getColor(R.color.campo_event_1), context.getColor(R.color.campo_event_2),
        context.getColor(R.color.campo_event_3), context.getColor(R.color.campo_event_4)
    )
    private val band = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = BlurMaskFilter(BAND_BLUR_DP * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val tick = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        alpha = TICK_ALPHA
        textSize = sp(TICK_SP)
    }
    private val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        typeface = Typeface.SERIF
        textSize = sp(TITLE_SP)
    }
    private val place = TextPaint(tick).apply {
        alpha = PLACE_ALPHA
        letterSpacing = PLACE_SPACING
    }
    private val now = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        strokeWidth = NOW_DP * density
    }
    private val glow = Paint(now).apply {
        strokeWidth = GLOW_WIDTH_DP * density
        alpha = GLOW_ALPHA
        maskFilter = BlurMaskFilter(GLOW_BLUR_DP * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val rect = RectF()
    private var width = 0
    private var height = 0

    var hours = DayLayout.hours(emptyList())
    var placed: List<DayLayout.Placed> = emptyList()
    var showNow = false

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, context.resources.displayMetrics)

    fun resize(w: Int, h: Int) {
        width = w
        height = h
        field.setBounds((TICKS_DP * density).toInt(), 0, w, h)
    }

    fun eventAt(x: Float, y: Float): DayEvent? = placed.lastOrNull { bandRect(it).contains(x, y) }?.event

    private fun yOf(minute: Int): Float {
        val pad = PAD_DP * density
        return pad + DayLayout.y(minute, hours, height - 2 * pad)
    }

    fun draw(canvas: Canvas) {
        field.draw(canvas)
        for (hour in hours.first..hours.last step TICK_EVERY_HOURS) {
            val label = AppFormat.number(context, hour).padStart(2, '0')
            canvas.drawText(label, 0f, yOf(hour * MINUTES_PER_HOUR) + tick.textSize / 2, tick)
        }
        placed.forEachIndexed { i, item -> drawBand(canvas, item, palette[i % palette.size]) }
        if (showNow) drawNow(canvas)
    }

    private fun bandRect(item: DayLayout.Placed): RectF {
        val left = (TICKS_DP + INNER_DP) * density
        val columnWidth = (width - left - INNER_DP * density) / item.columns
        val x = left + columnWidth * item.column
        val y = yOf(item.span.start)
        val bottom = max(yOf(item.span.end), y + MIN_BAND_DP * density)
        val gutter = GUTTER_DP * density / 2
        rect.set(x + gutter, y + 1, x + columnWidth - gutter, bottom - 1)
        return rect
    }

    private fun drawBand(canvas: Canvas, item: DayLayout.Placed, color: Int) {
        val r = bandRect(item)
        band.color = color
        canvas.drawRoundRect(r, BAND_CORNER_DP * density, BAND_CORNER_DP * density, band)
        // Outside the block: in it, density would be the Canvas's own.
        val pad = TEXT_PAD_DP * density
        canvas.withClip(r) {
            val textWidth = r.width() - 2 * pad
            // A short band can't hold the padded title: centre it there instead of clipping it.
            val roomy = r.height() >= 2 * pad + title.descent() - title.ascent()
            val titleY =
                if (roomy) r.top + pad - title.ascent() else r.centerY() - (title.ascent() + title.descent()) / 2
            val name = TextUtils.ellipsize(item.event.title, title, textWidth, TextUtils.TruncateAt.END)
            drawText(name, 0, name.length, r.left + pad, titleY, title)
            val placeY = titleY + title.descent() - place.ascent()
            // The place goes only where it fits whole.
            if (item.event.location.isNotBlank() && placeY + place.descent() <= r.bottom - pad / 2) {
                val where = TextUtils.ellipsize(item.event.location, place, textWidth, TextUtils.TruncateAt.END)
                drawText(where, 0, where.length, r.left + pad, placeY, place)
            }
        }
    }

    private fun drawNow(canvas: Canvas) {
        val time = LocalTime.now()
        val minute = time.hour * MINUTES_PER_HOUR + time.minute
        if (minute !in hours.first * MINUTES_PER_HOUR..hours.last * MINUTES_PER_HOUR) return
        val y = yOf(minute)
        val left = TICKS_DP * density
        canvas.drawLine(left, y, width.toFloat(), y, glow)
        canvas.drawLine(left, y, width.toFloat(), y, now)
        canvas.drawCircle(left, y, DOT_DP * density, now)
    }

    private companion object {
        const val MINUTES_PER_HOUR = 60
        const val TICK_EVERY_HOURS = 2
        const val TICKS_DP = 26f
        const val INNER_DP = 8f
        const val PAD_DP = 8f
        const val GUTTER_DP = 4f
        const val MIN_BAND_DP = 20f
        const val TEXT_PAD_DP = 6f
        const val FIELD_BLUR_DP = 6f
        const val CORNER_DP = 6f
        const val BAND_BLUR_DP = 1.2f
        const val BAND_CORNER_DP = 4f
        const val TICK_SP = 9f
        const val TITLE_SP = 15f
        const val TICK_ALPHA = 115
        const val PLACE_ALPHA = 180
        const val PLACE_SPACING = 0.06f
        const val NOW_DP = 1.5f
        const val GLOW_WIDTH_DP = 4f
        const val GLOW_BLUR_DP = 3f
        const val GLOW_ALPHA = 150
        const val DOT_DP = 3.5f
    }
}
