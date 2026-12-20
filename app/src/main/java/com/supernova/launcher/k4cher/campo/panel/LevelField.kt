package com.supernova.launcher.k4cher.campo.panel

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.SeekBar
import com.supernova.launcher.R

// k4cher CAMPO panel: a level (brightness, a volume) as a soft field
// dragged sideways. The part up to the value is lighter, and lighter
// still the higher it goes, so the field reads like the thing it sets.
// Read by talkback as a slider.
internal class LevelField @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // Drawn at the field's start, a white line icon.
    var icon: Drawable? = null
        set(next) {
            field = next
            invalidate()
        }

    // Called with the value, 0 to 1, as the finger moves.
    var onChange: ((Float) -> Unit)? = null

    // A drag starts; false keeps the value where it is (a permission to ask).
    var onStart: (() -> Boolean)? = null

    var value = 0f
        set(next) {
            field = next.coerceIn(0f, 1f)
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val ink = context.getColor(R.color.campo_ink)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private var dragging = false

    init {
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun onDraw(canvas: Canvas) {
        val corner = CORNER_DP * density
        box.set(0f, 0f, width.toFloat(), height.toFloat())
        paint.color = ink
        paint.alpha = (BASE_ALPHA * FULL).toInt()
        canvas.drawRoundRect(box, corner, corner, paint)
        box.right = width * value
        paint.alpha = ((FILL_ALPHA + value * FILL_RANGE) * FULL).toInt()
        canvas.drawRoundRect(box, corner, corner, paint)
        icon?.let {
            val size = (ICON_DP * density).toInt()
            val left = (PAD_DP * density).toInt()
            val top = (height - size) / 2
            it.setBounds(left, top, left + size, top + size)
            it.draw(canvas)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                dragging = onStart?.invoke() ?: true
                if (dragging) follow(event.x)
            }
            MotionEvent.ACTION_MOVE -> if (dragging) follow(event.x)
            MotionEvent.ACTION_UP -> {
                if (dragging) follow(event.x)
                dragging = false
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> dragging = false
            else -> Unit
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private fun follow(x: Float) {
        value = x / width.coerceAtLeast(1)
        onChange?.invoke(value)
    }

    // Talkback: a slider in steps of a tenth.
    override fun getAccessibilityClassName(): CharSequence = SeekBar::class.java.name

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.rangeInfo = AccessibilityNodeInfo.RangeInfo.obtain(
            AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_PERCENT, 0f, PERCENT, value * PERCENT
        )
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        val step = when (action) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> STEP
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> -STEP
            else -> null
        } ?: return super.performAccessibilityAction(action, arguments)
        if (onStart?.invoke() != false) {
            value += step
            onChange?.invoke(value)
        }
        return true
    }

    private companion object {
        const val CORNER_DP = 6f
        const val ICON_DP = 18f
        const val PAD_DP = 14f
        const val BASE_ALPHA = 0.08f
        const val FILL_ALPHA = 0.18f
        const val FILL_RANGE = 0.4f
        const val FULL = 255
        const val PERCENT = 100f
        const val STEP = 0.1f
    }
}
