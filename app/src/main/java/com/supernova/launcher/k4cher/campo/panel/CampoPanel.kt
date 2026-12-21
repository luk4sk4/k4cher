package com.supernova.launcher.k4cher.campo.panel

import android.os.BatteryManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.campo.CampoSheetFrame
import com.supernova.launcher.k4cher.campo.CampoStore
import java.time.LocalDate
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

// k4cher CAMPO: its own pull-down panel, the swipe down on INICIO while
// CAMPO is on (diseno/conceptos/campo-sistema.html, row 1). It slides down
// over the home: the time and battery, the toggles, brightness and volumes
// to drag, and the notifications with what waits for the next delivery.
// A swipe up from its end, back or home closes it; "panel de Android"
// opens the system's own shade.
class CampoPanel internal constructor(
    private val activity: FragmentActivity,
    container: ViewGroup,
    systemPanel: () -> Unit
) {
    private val root: CampoSheetFrame = LayoutInflater.from(activity)
        .inflate(R.layout.view_campo_panel, container, false) as CampoSheetFrame
    private val date: TextView = root.findViewById(R.id.campoPanelDate)
    private val toggles = PanelToggles(activity, root.findViewById(R.id.campoPanelToggles))
    private val levels = PanelLevels(activity, root)
    private val notes = PanelNotifications(activity, root) { close() }

    var isOpen = false
        private set

    init {
        root.elevation = ELEVATION_DP * activity.resources.displayMetrics.density
        root.closesDownward = false
        root.scroller = root.findViewById<ScrollView>(R.id.campoPanelScroll)
        root.onClose = { close() }
        container.addView(root, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        root.findViewById<View>(R.id.campoPanelSystem).setOnClickListener {
            close(animate = false)
            systemPanel()
        }
        val content = root.findViewById<View>(R.id.campoPanelContent)
        val scroll = root.findViewById<View>(R.id.campoPanelScroll)
        // The status bar's height on the scroller, which clips to it: what
        // scrolls up goes under the bar's edge, not behind its icons.
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            scroll.setPadding(0, bars.top, 0, 0)
            content.setPadding(content.paddingLeft, 0, content.paddingRight, bars.bottom)
            insets
        }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(NotificationBatcher.changes, CampoStore.get(activity).snapshot) { _, _ -> }
                    .collect { if (isOpen) notes.render() }
            }
        }
        // Back from a settings page (do not disturb access, write settings):
        // what changed there shows.
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                if (isOpen) refresh()
            }

            override fun onPause(owner: LifecycleOwner) = toggles.stop()
        })
    }

    fun open() {
        if (isOpen) return
        isOpen = true
        refresh()
        root.findViewById<ScrollView>(R.id.campoPanelScroll).scrollTo(0, 0)
        root.visibility = View.VISIBLE
        val height = root.height.takeIf { it > 0 } ?: activity.resources.displayMetrics.heightPixels
        root.translationY = -height.toFloat()
        root.animate().translationY(0f).setDuration(OPEN_MS).setInterpolator(EASE_OUT).start()
        ViewCompat.requestApplyInsets(root)
    }

    fun close(animate: Boolean = true) {
        if (!isOpen) return
        isOpen = false
        toggles.stop()
        root.animate().cancel()
        if (!animate) {
            root.visibility = View.GONE
            root.translationY = 0f
            return
        }
        root.animate().translationY(-root.height.toFloat()).setDuration(CLOSE_MS)
            .setInterpolator(EASE_IN)
            .withEndAction { if (!isOpen) root.visibility = View.GONE }
            .start()
    }

    private fun refresh() {
        val battery = activity.getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val day = CampoDates.fullDay(activity, LocalDate.now())
        date.text = if (battery == null || battery < 0) {
            day
        } else {
            activity.getString(R.string.k4cher_panel_date_battery, day, AppFormat.number(activity, battery))
        }
        toggles.start()
        levels.refresh()
        notes.render()
    }

    private companion object {
        const val ELEVATION_DP = 15f
        const val OPEN_MS = 260L
        const val CLOSE_MS = 200L
        val EASE_OUT = DecelerateInterpolator(2f)
        val EASE_IN = AccelerateInterpolator(1.5f)
    }
}
