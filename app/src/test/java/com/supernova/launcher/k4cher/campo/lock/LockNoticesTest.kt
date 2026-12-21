package com.supernova.launcher.k4cher.campo.lock

import com.supernova.launcher.k4cher.campo.lock.LockNotices.Mark
import com.supernova.launcher.k4cher.campo.lock.LockNotices.Notice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LockNoticesTest {

    private fun notice(pkg: String, time: Long = 0L, user: Int = 0) =
        Notice(pkg, user, time, false, false, "$pkg-$time", hasContent = true, secret = false)

    @Test
    fun `one mark per app, counting its notifications, newest app first`() {
        val marks = LockNotices.marks(
            listOf(notice("chat", 1), notice("mail", 5), notice("chat", 3), notice("chat", 2)),
            "me"
        )
        assertEquals(listOf(Mark("mail", 0, 1), Mark("chat", 0, 3)), marks)
    }

    @Test
    fun `ongoing, secret, empty and own notifications get no mark`() {
        val marks = LockNotices.marks(
            listOf(
                notice("music").copy(ongoing = true),
                notice("bank").copy(secret = true),
                notice("sync").copy(hasContent = false),
                notice("me"),
                notice("chat")
            ),
            "me"
        )
        assertEquals(listOf(Mark("chat", 0, 1)), marks)
    }

    @Test
    fun `a summary counts only when it came alone`() {
        val withChildren = listOf(
            notice("chat", 1).copy(isGroupSummary = true, groupKey = "g"),
            notice("chat", 2).copy(groupKey = "g"),
            notice("chat", 3).copy(groupKey = "g")
        )
        assertEquals(listOf(Mark("chat", 0, 2)), LockNotices.marks(withChildren, "me"))
        val alone = listOf(notice("mail", 1).copy(isGroupSummary = true, groupKey = "m"))
        assertEquals(listOf(Mark("mail", 0, 1)), LockNotices.marks(alone, "me"))
    }

    @Test
    fun `a work profile's app is an app of its own`() {
        val marks = LockNotices.marks(listOf(notice("mail", 1), notice("mail", 2, user = 10)), "me")
        assertEquals(listOf(Mark("mail", 10, 1), Mark("mail", 0, 1)), marks)
        assertEquals("10/mail", marks.first().key)
    }

    @Test
    fun `at most a row of marks`() {
        val many = (1..12).map { notice("app$it", it.toLong()) }
        val marks = LockNotices.marks(many, "me")
        assertEquals(LockNotices.MAX_MARKS, marks.size)
        assertEquals("app12", marks.first().packageName)
    }

    @Test
    fun `the number says nothing for one and stops at nine`() {
        val number: (Int) -> String = { it.toString() }
        assertNull(LockNotices.countText(1, number))
        assertEquals("2", LockNotices.countText(2, number))
        assertEquals("9", LockNotices.countText(9, number))
        assertEquals("9+", LockNotices.countText(40, number))
    }
}
