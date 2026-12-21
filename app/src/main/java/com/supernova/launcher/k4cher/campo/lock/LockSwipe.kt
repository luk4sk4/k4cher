package com.supernova.launcher.k4cher.campo.lock

import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration

// k4cher CAMPO lock screen: the swipe up that unlocks, from anywhere on the
// screen, the marks and reading lines included. The content follows the
// finger up and fades; let go short of the mark and it settles back.
// [handle] sees every touch first (from dispatchTouchEvent): true once the
// touch is a swipe, and from then on the views under it get a cancel.
internal class LockSwipe(private val content: View, private val onUnlock: () -> Unit) {

    private val density = content.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(content.context).scaledTouchSlop
    private val fling = ViewConfiguration.get(content.context).scaledMinimumFlingVelocity * FLING_FACTOR.toFloat()
    private var downY = 0f
    private var dragging = false
    private var velocity: VelocityTracker? = null

    fun handle(event: MotionEvent): Boolean = when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            down(event)
            false
        }
        MotionEvent.ACTION_MOVE -> {
            move(event)
            dragging
        }
        MotionEvent.ACTION_UP -> release(event)
        MotionEvent.ACTION_CANCEL -> {
            settle()
            dragging.also { dragging = false }
        }
        else -> dragging
    }

    private fun down(event: MotionEvent) {
        downY = event.rawY
        dragging = false
        velocity?.recycle()
        velocity = VelocityTracker.obtain().apply { addMovement(event) }
    }

    private fun move(event: MotionEvent) {
        velocity?.addMovement(event)
        val dy = event.rawY - downY
        if (!dragging && dy < -slop) dragging = true
        if (!dragging) return
        val up = (-dy).coerceAtLeast(0f)
        content.translationY = -up * FOLLOW
        content.alpha = 1f - (up / (DISTANCE_DP * density) * FADE).coerceIn(0f, FADE)
    }

    private fun release(event: MotionEvent): Boolean {
        val was = dragging
        dragging = false
        val tracker = velocity ?: return was
        tracker.addMovement(event)
        tracker.computeCurrentVelocity(MILLIS_PER_SECOND)
        val dy = event.rawY - downY
        if (was && LockRules.isUnlockSwipe(dy, tracker.yVelocity, DISTANCE_DP * density, fling)) {
            onUnlock()
        } else {
            settle()
        }
        tracker.recycle()
        velocity = null
        return was
    }

    // Back where it was: after a short swipe, or a cancelled unlock.
    fun settle() {
        content.animate().translationY(0f).alpha(1f).setDuration(SETTLE_MS).start()
    }

    private companion object {
        const val DISTANCE_DP = 140f
        const val FOLLOW = 0.5f
        const val FADE = 0.6f
        const val FLING_FACTOR = 4
        const val SETTLE_MS = 220L
        const val MILLIS_PER_SECOND = 1000
    }
}
