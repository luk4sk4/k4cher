package com.supernova.launcher.k4cher.campo

import android.view.MotionEvent
import com.supernova.launcher.k4cher.campo.drawer.CampoDrawer
import com.supernova.launcher.k4cher.campo.panel.CampoPanel

// k4cher CAMPO: what opens over the pages, the drawer from below and the
// panel from above, one at a time. Back and a home press close them first.
class CampoOverlays internal constructor(private val drawer: CampoDrawer, private val panel: CampoPanel) {

    val isOpen: Boolean get() = drawer.isOpen || panel.isOpen

    private var heldStream = false

    // Whether this touch stream is theirs: decided at its press and held to
    // its lift, so the swipe that closes one never reaches the home under it
    // as a gesture of its own (a swipe up closing the panel opened the drawer).
    fun ownsStream(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) heldStream = isOpen
        return heldStream || isOpen
    }

    fun openDrawer(forSearch: Boolean) {
        panel.close(animate = false)
        drawer.open(forSearch)
    }

    fun openPanel() {
        drawer.close(animate = false)
        panel.open()
    }

    // A step back: the drawer lets go of a query or category first.
    fun back() {
        if (drawer.isOpen) drawer.back()
        panel.close()
    }

    // True when something was open.
    fun closeAll(animate: Boolean): Boolean {
        val open = isOpen
        drawer.close(animate)
        panel.close(animate)
        return open
    }
}
