package com.supernova.launcher.k4cher.campo.panel

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

// k4cher CAMPO panel: a notification row that follows a sideways drag and,
// let go far enough either way, slides out and runs [onGone]. Until it
// slides, the press, its ripple and its click stay the row's own.
internal class SwipeAway(private val row: View, private val onGone: () -> Unit) : View.OnTouchListener {

    private val slop = ViewConfiguration.get(row.context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var sliding = false

    // The row's own onTouchEvent clicks; this only adds the slide.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        val dx = event.rawX - downX
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                sliding = false
            }
            MotionEvent.ACTION_MOVE -> if (!sliding) startSlide(view, event, dx)
            else -> Unit
        }
        val lifted = event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL
        when {
            !sliding -> view.onTouchEvent(event)
            lifted -> settle(if (event.actionMasked == MotionEvent.ACTION_UP) dx else 0f)
            else -> slide(dx)
        }
        return true
    }

    private fun startSlide(view: View, event: MotionEvent, dx: Float) {
        if (abs(dx) <= slop || abs(dx) <= abs(event.rawY - downY)) return
        sliding = true
        row.parent?.requestDisallowInterceptTouchEvent(true)
        val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
        view.onTouchEvent(cancel)
        cancel.recycle()
    }

    private fun slide(dx: Float) {
        row.translationX = dx
        row.alpha = 1f - (abs(dx) / row.width.coerceAtLeast(1)).coerceAtMost(1f)
    }

    private fun settle(dx: Float) {
        sliding = false
        if (abs(dx) > row.width * GONE_FRACTION) {
            val out = if (dx > 0) row.width.toFloat() else -row.width.toFloat()
            row.animate().translationX(out).alpha(0f).setDuration(OUT_MS).withEndAction(onGone).start()
        } else {
            row.animate().translationX(0f).alpha(1f).setDuration(OUT_MS).start()
        }
    }

    private companion object {
        const val GONE_FRACTION = 0.35f
        const val OUT_MS = 180L
    }
}
