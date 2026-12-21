package com.supernova.launcher.k4cher.extras

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.notify.DeliverySheet
import java.time.LocalTime
import kotlinx.coroutines.launch

// k4cher CAMPO: the extras' three lines on the widgets page, under the
// guard's: notification deliveries, grey for censored apps and uninstall
// protection, each saying where it stands and opening its sheet. Read
// again on every change and every return (a permission or the admin may
// have changed in Settings).
class ExtrasRows(private val activity: FragmentActivity, page: View) {

    private val deliveries: TextView = page.findViewById(R.id.campoWidgetsDeliveries)
    private val gray: TextView = page.findViewById(R.id.campoWidgetsGray)
    private val protect: TextView = page.findViewById(R.id.campoWidgetsProtect)
    private val store = ExtrasStore.get(activity)

    init {
        val closed = { render(store.current()) }
        deliveries.setOnClickListener { DeliverySheet(activity, closed).open() }
        gray.setOnClickListener { GraySheet(activity, closed).open() }
        protect.setOnClickListener { ProtectSheet(activity, closed).open() }
        activity.lifecycle.addObserver(
            LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) render(store.current()) }
        )
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) { store.state.collect(::render) }
        }
    }

    private fun render(extras: Extras) {
        deliveries.text = if (extras.deliveriesOn) {
            activity.getString(R.string.k4cher_deliveries_entry_on, joinTimes(activity, extras.deliveries))
        } else {
            activity.getString(R.string.k4cher_deliveries_entry_off)
        }
        gray.setText(
            when {
                !extras.grayOn -> R.string.k4cher_gray_entry_off
                !Grayscale.get(activity).canWrite() -> R.string.k4cher_gray_entry_permission
                extras.grayHalf -> R.string.k4cher_gray_entry_half
                else -> R.string.k4cher_gray_entry_on
            }
        )
        protect.setText(
            if (K4cherAdmin.isActive(activity)) R.string.k4cher_protect_entry_on else R.string.k4cher_protect_entry_off
        )
    }

    companion object {
        // "12:00 y 18:00", "9:00, 14:00 y 21:00".
        fun joinTimes(context: Context, times: List<LocalTime>): String {
            val words = times.map { CampoDates.time(context, it) }
            if (words.size < 2) return words.joinToString()
            return context.getString(R.string.k4cher_times_and, words.dropLast(1).joinToString(", "), words.last())
        }
    }
}
