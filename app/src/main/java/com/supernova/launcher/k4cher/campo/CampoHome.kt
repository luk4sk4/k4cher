package com.supernova.launcher.k4cher.campo

import android.view.View
import android.view.ViewStub
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.databinding.ActivityLauncherBinding
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.Gate
import com.supernova.launcher.ui.LauncherUiState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

// k4cher CAMPO: the home that stands in for Supernova's workspace and dock
// while CAMPO is on. Supernova's views stay where they are, hidden under it
// (coverChrome), so merging upstream stays cheap. Taps on an app go through
// the launcher's own launch, so the gate still stands in front of them;
// the launcher's touch routing still reads swipes over it (drawer, shade).
class CampoHome private constructor(
    private val activity: ComponentActivity,
    val root: View,
    private val state: StateFlow<LauncherUiState>,
    host: Host
) {
    // What CAMPO asks of the launcher.
    interface Host {
        fun launch(app: LaunchableApp, anchor: View)
        fun censorRow(app: LaunchableApp): String
        fun pickLevel(app: LaunchableApp)
        fun openAppInfo(app: LaunchableApp)
    }

    private val store = CampoStore.get(activity)
    private val focus = FocusStore.get(activity)
    private val clock = CampoClock(activity, root)
    private val music = CampoMusic(activity, root)
    private val apps = CampoApps(activity, root, host) { togglePin(it) }

    init {
        applyInsets()
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                clock.calendar.onShown()
                music.media.onShown()
            }

            override fun onResume(owner: LifecycleOwner) = clock.refreshWarmth(launchablePackages())

            override fun onStop(owner: LifecycleOwner) {
                clock.calendar.onHidden()
                music.media.onHidden()
            }
        })
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { clock.calendar.state.collect(clock::renderCalendar) }
                launch { music.media.state.collect(music::render) }
                combine(state, store.snapshot, focus.levelChanges) { ui, pins, _ -> ui to pins }
                    .collect { (ui, pins) -> renderApps(ui, pins) }
            }
        }
    }

    private fun applyInsets() {
        val content = root.findViewById<View>(R.id.campoContent)
        val top = content.paddingTop
        val bottom = content.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(view.paddingLeft, top + bars.top, view.paddingRight, bottom + bars.bottom)
            insets
        }
    }

    private fun launchablePackages(): Set<String> =
        state.value.apps.mapTo(mutableSetOf()) { it.packageName } - activity.packageName

    private fun renderApps(ui: LauncherUiState, pins: CampoStore.Snapshot?) {
        if (!ui.loaded || pins == null) return
        val keys = pins.pins ?: CampoPins.defaults(ui.model.items).also(store::setPins)
        val byKey = ui.apps.filterNot { it.privateSpace }.associateBy(Gate::keyOf)
        apps.render(keys.mapNotNull(byKey::get), focus::levelOf)
    }

    private fun currentPins(): List<String> =
        store.snapshot.value?.pins ?: CampoPins.defaults(state.value.model.items)

    fun isPinned(app: LaunchableApp): Boolean = Gate.keyOf(app) in currentPins()

    // The drawer menu's row: pin or unpin, whichever it is not.
    fun pinRowLabel(app: LaunchableApp): String =
        activity.getString(if (isPinned(app)) R.string.k4cher_campo_unpin else R.string.k4cher_campo_pin)

    fun togglePin(app: LaunchableApp) {
        val key = Gate.keyOf(app)
        activity.lifecycleScope.launch {
            val done = store.updatePins(CampoPins.defaults(state.value.model.items)) { keys ->
                if (key in keys) CampoPins.unpin(keys, key) else CampoPins.pin(keys, key)
            }
            if (!done) {
                Toast.makeText(activity, R.string.k4cher_campo_full, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Supernova's workspace, dock, page dots and search bar, out of sight
    // and out of reach under this home. The launcher calls it again each
    // time it sets their visibility itself.
    fun coverChrome(binding: ActivityLauncherBinding) {
        listOf(
            binding.workspacePager, binding.pageIndicator, binding.dockBar,
            binding.dockSwipeIndicator, binding.desktopSearchBar, binding.desktopSearchWidget
        ).forEach { it.visibility = View.INVISIBLE }
    }

    companion object {
        // Null while CAMPO is off: Supernova's home is left as it is.
        fun attach(
            activity: ComponentActivity,
            stub: ViewStub,
            state: StateFlow<LauncherUiState>,
            host: Host
        ): CampoHome? {
            if (!CampoStore.get(activity).enabled()) return null
            return CampoHome(activity, stub.inflate(), state, host)
        }
    }
}
