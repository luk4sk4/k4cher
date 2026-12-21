package com.supernova.launcher.k4cher.extras

// k4cher: uninstall protection during a focus. k4cher is a device admin
// with no policies at all (K4cherAdmin): Android won't uninstall an active
// admin, nor force-stop it or clear its data, until it is switched off,
// and switching it off always goes through Settings' "device admin apps"
// list or its confirmation screen (DeviceAdminAdd), App info's Uninstall
// included. While a focus or a schedule runs, the guard keeps those two
// screens closed; outside them nothing is kept closed and the switch is
// free. Pure, so tested apart from the service.
object Protection {

    // The screens that list device admins or switch one off, by their AOSP
    // class names (an activity's own, or an alias of Settings).
    private val SCREENS = listOf("DeviceAdminAdd", "DeviceAdminSettings")

    fun isAdminScreen(className: String?): Boolean =
        className != null && SCREENS.any { className.contains(it) }

    // [blocking]: a focus or a schedule runs now.
    fun keepsClosed(adminActive: Boolean, blocking: Boolean, className: String?): Boolean =
        adminActive && blocking && isAdminScreen(className)

    // From k4cher's own switch: only outside a focus or a schedule.
    fun canSwitchOff(blocking: Boolean): Boolean = !blocking
}
