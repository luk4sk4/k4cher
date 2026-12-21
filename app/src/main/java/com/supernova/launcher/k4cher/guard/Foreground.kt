package com.supernova.launcher.k4cher.guard

// k4cher: what a window-state event says about the app in front, after
// Defang's DefangAccessibilityService: the shade, the volume panel and
// keyboards float over an app without it leaving (IGNORE), as does the
// task switcher; a launcher, or one of k4cher's own screens, means no app
// of the user's is in front (NONE).
object Foreground {

    enum class Kind { IGNORE, NONE, APP }

    // Windows of the system that come and go over the app in front: the
    // shade, the resolver, and the permission dialogs an app asks for as it
    // starts (they would otherwise stand in for the app itself).
    val TRANSIENT = setOf(
        "com.android.systemui", "android", "com.android.permissioncontroller",
        "com.google.android.permissioncontroller"
    )

    fun classify(
        packageName: String,
        className: String?,
        ownPackage: String,
        transient: Set<String>,
        homes: Set<String>
    ): Kind = when {
        packageName == ownPackage -> Kind.NONE
        packageName in transient || packageName in TRANSIENT -> Kind.IGNORE
        className.orEmpty().contains("Recents") -> Kind.IGNORE
        packageName in homes -> Kind.NONE
        else -> Kind.APP
    }

    // A gate or card is put up at most once per app in [windowMs]: an app
    // fires a burst of events as it starts (a notification's trampoline,
    // then its activity), and the gate going up makes it fire more.
    fun shouldShow(packageName: String, lastShown: String?, lastShownMs: Long, nowMs: Long, windowMs: Long): Boolean =
        packageName != lastShown || nowMs - lastShownMs >= windowMs
}
