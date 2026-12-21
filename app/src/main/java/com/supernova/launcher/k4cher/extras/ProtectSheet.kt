package com.supernova.launcher.k4cher.extras

import android.os.Handler
import android.os.Looper
import androidx.fragment.app.FragmentActivity
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.guard.GuardPolicy
import com.supernova.launcher.k4cher.guard.GuardStore
import java.time.ZonedDateTime

// k4cher extras: uninstall protection's sheet. What it is, and one line:
// off, a tap asks Android to make k4cher an admin (its own screen, with
// why); on, a tap switches it off, unless a focus or a schedule runs, when
// it says calmly that it can't until it ends.
class ProtectSheet(private val activity: FragmentActivity, private val onClosed: () -> Unit = {}) {

    private val handler = Handler(Looper.getMainLooper())

    fun open() {
        val sheet = ExtraSheet(activity, R.string.k4cher_protect_title, R.string.k4cher_protect_body, onClosed)
        var refused = false
        val line = sheet.row {
            refused = false
            when {
                !K4cherAdmin.isActive(activity) -> K4cherAdmin.ask(activity)
                Protection.canSwitchOff(blocking()) -> {
                    K4cherAdmin.remove(activity)
                    // Android drops the admin a moment later.
                    handler.postDelayed({ sheet.render() }, SETTLE_MS)
                }
                else -> refused = true
            }
        }
        sheet.render = {
            val active = K4cherAdmin.isActive(activity)
            line.setText(if (active) R.string.k4cher_protect_on else R.string.k4cher_protect_off)
            sheet.note(null, if (refused) activity.getString(R.string.k4cher_protect_locked) else null)
        }
        sheet.show()
    }

    private fun blocking(): Boolean =
        GuardPolicy.activeBlocks(GuardStore.get(activity).current(), ZonedDateTime.now()).isNotEmpty()

    private companion object {
        const val SETTLE_MS = 400L
    }
}
