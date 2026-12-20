package com.supernova.launcher.k4cher.campo

import android.animation.ValueAnimator
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import androidx.annotation.ColorRes

// k4cher CAMPO: a field of colour with soft edges, the one shape the whole
// look is made of. A solid colour or a top-to-bottom gradient, blurred at
// the edges with a BlurMaskFilter (hardware-accelerated since API 28) and
// drawn inset by the blur so the soft edge stays inside the bounds.
class FieldDrawable(private val blurPx: Float, private val cornerPx: Float) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        if (blurPx > 0f) maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
    }
    private val rect = RectF()
    private var colors = intArrayOf(0)
    private var positions: FloatArray? = null
    private var animator: ValueAnimator? = null

    // One colour, or several stops from top to bottom.
    fun setColors(next: IntArray, stops: FloatArray? = null) {
        animator?.cancel()
        apply(next, stops)
    }

    // Eases from the colours shown now to [next], stop by stop. Gradients
    // with a different number of stops jump instead.
    fun animateTo(next: IntArray, stops: FloatArray? = null, durationMs: Long = DEFAULT_ANIMATION_MS) {
        animator?.cancel()
        val from = colors.copyOf()
        if (from.size != next.size || from.contentEquals(next)) {
            apply(next, stops)
            return
        }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                apply(IntArray(next.size) { CampoWarmth.blend(from[it], next[it], t) }, stops)
            }
            start()
        }
    }

    private fun apply(next: IntArray, stops: FloatArray?) {
        colors = next
        positions = stops
        rebuildShader()
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        rect.set(bounds)
        rect.inset(blurPx, blurPx)
        rebuildShader()
    }

    private fun rebuildShader() {
        if (colors.size < 2) {
            paint.shader = null
            paint.color = colors.firstOrNull() ?: 0
        } else {
            paint.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, colors, positions, Shader.TileMode.CLAMP)
        }
    }

    override fun draw(canvas: Canvas) {
        if (rect.isEmpty) return
        canvas.drawRoundRect(rect, cornerPx, cornerPx, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        private const val DEFAULT_ANIMATION_MS = 600L
        private const val BLUR_DP = 6f
        private const val CORNER_DP = 6f

        // [view]'s background as a still field of one colour.
        fun paint(view: View, @ColorRes color: Int, blurDp: Float = BLUR_DP, cornerDp: Float = CORNER_DP) {
            val density = view.resources.displayMetrics.density
            view.background = FieldDrawable(blurDp * density, cornerDp * density).apply {
                setColors(intArrayOf(view.context.getColor(color)))
            }
        }
    }
}
