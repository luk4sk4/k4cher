package com.supernova.launcher.k4cher.campo

import com.supernova.launcher.k4cher.campo.drawer.CampoDrawer

// k4cher CAMPO: what opens over the pages, the drawer from below (and the
// panel from above), one at a time. Back and a home press close them first.
class CampoOverlays internal constructor(private val drawer: CampoDrawer) {

    val isOpen: Boolean get() = drawer.isOpen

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
