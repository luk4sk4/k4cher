package com.supernova.launcher.k4cher.campo.lock

// k4cher CAMPO lock screen: which apps get a mark for their notifications.
// Only the app's white glyph and how many, never a title or a line of text:
// the lock screen is seen by whoever picks the phone up. Pure, so it is
// tested off the device.
object LockNotices {

    // The parts of a StatusBarNotification the rules read.
    data class Notice(
        val packageName: String,
        // UserHandle's id: a work profile's app is an app of its own.
        val userId: Int,
        val postTime: Long,
        // Music, a download, a running service: what the app is doing, not
        // something waiting for the user.
        val ongoing: Boolean,
        val isGroupSummary: Boolean,
        val groupKey: String,
        val hasContent: Boolean,
        // The app asked for it never to show on a lock screen
        // (Notification.VISIBILITY_SECRET).
        val secret: Boolean
    )

    // One app's mark: its key ("$userId/$packageName") and how many of its
    // notifications wait.
    data class Mark(val packageName: String, val userId: Int, val count: Int) {
        val key: String get() = "$userId/$packageName"
    }

    const val MAX_MARKS = 7
    private const val MAX_COUNT = 9

    // The marks, newest app first, at most MAX_MARKS. [ownPackage]'s own
    // notifications never get one. A group's summary only counts when it
    // came alone, as for the badges: with its children it is the same news
    // twice.
    fun marks(notices: List<Notice>, ownPackage: String): List<Mark> {
        val withChildren = notices.filterNot { it.isGroupSummary }.mapTo(HashSet()) { it.groupKey }
        return notices
            .asSequence()
            .filter { !it.ongoing && !it.secret && it.hasContent && it.packageName != ownPackage }
            .filter { !it.isGroupSummary || it.groupKey !in withChildren }
            .groupBy { it.userId to it.packageName }
            .map { (app, group) -> Triple(app, group.size, group.maxOf { it.postTime }) }
            .sortedByDescending { it.third }
            .take(MAX_MARKS)
            .map { (app, count, _) -> Mark(app.second, app.first, count) }
    }

    // What the small number beside a glyph says: nothing for one, "9+"
    // past nine.
    fun countText(count: Int, number: (Int) -> String): String? = when {
        count <= 1 -> null
        count > MAX_COUNT -> number(MAX_COUNT) + "+"
        else -> number(count)
    }
}
