package com.supernova.launcher.k4cher.campo.lock

// k4cher CAMPO lock screen: when it comes up and when it has to go. Pure,
// so the rules that keep it from ever standing in the user's way are
// tested off the device.
object LockRules {

    // At the screen going off: put the lock screen up, ready for when it
    // comes back on. Never during a call (the screen goes off against the
    // ear) or while the phone rings, and only with CAMPO and the setting on.
    fun showAtScreenOff(campoOn: Boolean, settingOn: Boolean, inCall: Boolean): Boolean =
        campoOn && settingOn && !inCall

    // Whether it may stay. While the screen is off nothing is decided: the
    // keyguard may lock a moment after. Once the screen is on, only over a
    // locked keyguard: an unlocked phone (no lock set, a lock delay not run
    // out, an unlock by fingerprint or face) never sees it.
    fun mayStay(screenOn: Boolean, keyguardLocked: Boolean): Boolean = !screenOn || keyguardLocked

    // A swipe up, as the system keyguard's: past [distancePx], or a quick
    // flick upward past a third of it.
    fun isUnlockSwipe(dy: Float, velocityY: Float, distancePx: Float, flingPx: Float): Boolean =
        dy <= -distancePx || (dy <= -distancePx / FLING_SHARE && velocityY <= -flingPx)

    private const val FLING_SHARE = 3f
}
