package com.supernova.launcher.k4cher.campo

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

// k4cher CAMPO: a full-screen sheet (the drawer, the panel) that follows a
// finger dragging it back where it came from and closes when let go far or
// fast enough. The drag only starts once [scroller] can go no further that
// way, so the list inside still scrolls; short of the mark the sheet
// settles back.
class CampoSheetFrame @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    // Which way a drag closes it: down for the drawer, up for the panel.
    var closesDownward = true
    var scroller: View? = null
    var onClose: (() -> Unit)? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val flingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity * FLING_FACTOR
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var velocity: VelocityTracker? = null

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> if (!dragging && startsDrag(ev)) {
                dragging = true
                downY = ev.rawY
                velocity?.recycle()
                velocity = VelocityTracker.obtain()
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            else -> Unit
        }
        return dragging
    }

    private fun startsDrag(ev: MotionEvent): Boolean {
        val dy = ev.rawY - downY
        val dx = ev.rawX - downX
        if (abs(dy) < slop || abs(dy) < abs(dx)) return false
        val toward = if (closesDownward) dy > 0 else dy < 0
        val direction = if (closesDownward) -1 else 1
        return toward && scroller?.canScrollVertically(direction) != true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!dragging) {
            // Bare background takes the press, so its drag reaches here
            // too; a tap on it is a click that does nothing.
            if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
            if (event.actionMasked == MotionEvent.ACTION_MOVE && startsDrag(event)) {
                dragging = true
                downY = event.rawY
                velocity = VelocityTracker.obtain()
            }
            return true
        }
        velocity?.addMovement(event)
        val dy = event.rawY - downY
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> translationY = if (closesDownward) dy.coerceAtLeast(0f) else dy.coerceAtMost(0f)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> finishDrag(event.actionMasked == MotionEvent.ACTION_UP)
            else -> Unit
        }
        return true
    }

    // A tap on bare background does nothing, but it is still a click.
    override fun performClick(): Boolean = super.performClick()

    private fun finishDrag(lifted: Boolean) {
        dragging = false
        val tracker = velocity
        tracker?.computeCurrentVelocity(MILLIS_PER_SECOND)
        val speed = (tracker?.yVelocity ?: 0f) * if (closesDownward) 1 else -1
        tracker?.recycle()
        velocity = null
        val far = abs(translationY) > height * CLOSE_FRACTION
        if (lifted && (far || speed > flingVelocity)) {
            onClose?.invoke()
        } else {
            animate().translationY(0f).setDuration(SETTLE_MS).start()
        }
    }

    private companion object {
        const val CLOSE_FRACTION = 0.22f
        const val FLING_FACTOR = 8
        const val MILLIS_PER_SECOND = 1000
        const val SETTLE_MS = 180L
    }
}
