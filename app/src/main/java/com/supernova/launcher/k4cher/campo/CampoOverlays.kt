package com.supernova.launcher.k4cher.campo

import android.view.MotionEvent
import com.supernova.launcher.k4cher.campo.drawer.CampoDrawer

// k4cher CAMPO: what opens over the pages: the drawer from below. Back and a
// home press close it first. (Swiping down opens Android's own panel.)
class CampoOverlays internal constructor(private val drawer: CampoDrawer) {

    val isOpen: Boolean get() = drawer.isOpen

    private var heldStream = false

    // Whether this touch stream is the drawer's: decided at its press and
    // held to its lift, so the swipe that closes it never reaches the home
    // under it as a gesture of its own.
    fun ownsStream(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) heldStream = isOpen
        return heldStream || isOpen
    }

    fun openDrawer(forSearch: Boolean) = drawer.open(forSearch)

    // A step back: the drawer lets go of a query or category first.
    fun back() {
        if (drawer.isOpen) drawer.back()
    }

    // True when something was open.
    fun closeAll(animate: Boolean): Boolean {
        val open = isOpen
        drawer.close(animate)
        return open
    }
}
