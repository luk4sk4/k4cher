package com.supernova.launcher.k4cher.guard

import android.content.Context
import android.widget.Toast
import com.supernova.launcher.R
import com.supernova.launcher.SupernovaAccessibilityService
import com.supernova.launcher.k4cher.CensorLevel
import com.supernova.launcher.k4cher.FocusStore
import java.time.ZonedDateTime

// k4cher: what a running focus or schedule keeps from being loosened, so
// the way out is a paracaídas and not a setting: an app's level can't go
// down, the rest and the paracaídas a day stay as they are, and a schedule
// can't be changed or deleted while it runs. Making things stricter is
// always free. Only while the guard really runs: with its service off in
// Settings nothing is kept, so nobody is ever locked out of a schedule
// that covers every hour.
object GuardLock {

    fun isLooser(from: CensorLevel, to: CensorLevel): Boolean = strictness(to) < strictness(from)

    private fun strictness(level: CensorLevel): Int = when (level) {
        CensorLevel.FREE -> 0
        CensorLevel.HALF -> 1
        CensorLevel.CENSORED -> 2
    }

    // Whether [scheduleId] is one of the stretches running now.
    fun runs(blocks: List<Block>, scheduleId: String): Boolean = blocks.any { it.scheduleId == scheduleId }

    // Says so and returns true when these apps can't go to [level] now.
    fun refusesLevel(context: Context, packages: Collection<String>, level: CensorLevel): Boolean {
        val store = FocusStore.get(context)
        return packages.any { isLooser(store.levelOf(it), level) } && refusesSettings(context)
    }

    // The same for the rest and the paracaídas a day.
    fun refusesSettings(context: Context): Boolean = tell(context, blocks(context).isNotEmpty())

    // The same for a change to a schedule.
    fun refusesSchedule(context: Context, scheduleId: String): Boolean =
        tell(context, runs(blocks(context), scheduleId))

    private fun blocks(context: Context): List<Block> =
        if (SupernovaAccessibilityService.isRunning()) {
            GuardPolicy.activeBlocks(GuardStore.get(context).current(), ZonedDateTime.now())
        } else {
            emptyList()
        }

    private fun tell(context: Context, refused: Boolean): Boolean {
        if (refused) Toast.makeText(context, R.string.k4cher_guard_locked, Toast.LENGTH_LONG).show()
        return refused
    }
}
