package com.supernova.launcher.k4cher.notify

import android.view.View
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.extras.Extras
import com.supernova.launcher.k4cher.extras.ExtrasStore
import java.time.LocalDateTime
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

// k4cher CAMPO: INICIO's faint "3 retenidas · 18:00" under the use line,
// only while the deliveries are on and hold something; a tap opens their
// sheet. Nothing held, nothing shown.
class HomeHeldLine(private val activity: FragmentActivity, root: View) {

    private val line: TextView = root.findViewById(R.id.campoHeld)
    private val store = ExtrasStore.get(activity)

    init {
        line.setOnClickListener { DeliverySheet(activity).open() }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(NotificationBatcher.changes, store.state) { _, extras -> extras }.collect(::render)
            }
        }
    }

    private fun render(extras: Extras) {
        // Off, what may still wait isn't k4cher's to time.
        val held = if (extras.deliveriesOn) NotificationBatcher.heldPackages().size else 0
        line.visibility = if (held > 0) View.VISIBLE else View.GONE
        if (held == 0) return
        val next = CampoDates.time(
            activity, Batching.nextDelivery(LocalDateTime.now(), extras.deliveries).toLocalTime()
        )
        line.text = activity.resources.getQuantityString(
            R.plurals.k4cher_held_home, held, AppFormat.number(activity, held), next
        )
    }
}
