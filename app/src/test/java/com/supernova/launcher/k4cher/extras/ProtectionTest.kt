package com.supernova.launcher.k4cher.extras

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionTest {

    private val confirm = "com.android.settings.applications.specialaccess.deviceadmin.DeviceAdminAdd"
    private val list = "com.android.settings.Settings\$DeviceAdminSettingsActivity"

    @Test
    fun `the admin list and its switch-off screen are the admin screens`() {
        assertTrue(Protection.isAdminScreen(confirm))
        assertTrue(Protection.isAdminScreen(list))
        assertFalse(Protection.isAdminScreen("com.android.settings.Settings\$AccessibilitySettingsActivity"))
        assertFalse(Protection.isAdminScreen("com.android.settings.spa.SpaActivity"))
        assertFalse(Protection.isAdminScreen(null))
    }

    @Test
    fun `closed only with the admin on and a focus or schedule running`() {
        assertTrue(Protection.keepsClosed(adminActive = true, blocking = true, className = confirm))
        assertFalse(Protection.keepsClosed(adminActive = true, blocking = false, className = confirm))
        assertFalse(Protection.keepsClosed(adminActive = false, blocking = true, className = list))
        assertFalse(Protection.keepsClosed(adminActive = true, blocking = true, className = "com.android.dialer.Main"))
    }

    @Test
    fun `k4cher's own switch goes off only outside a focus`() {
        assertTrue(Protection.canSwitchOff(blocking = false))
        assertFalse(Protection.canSwitchOff(blocking = true))
    }
}
