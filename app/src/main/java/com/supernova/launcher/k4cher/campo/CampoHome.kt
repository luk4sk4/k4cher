package com.supernova.launcher.k4cher.campo

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewStub
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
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
import com.supernova.launcher.k4cher.campo.calendar.CalendarPage
import com.supernova.launcher.k4cher.campo.centralita.CentralitaSync
import com.supernova.launcher.k4cher.campo.drawer.CampoDrawer
import com.supernova.launcher.k4cher.campo.reading.HomeReadingLine
import com.supernova.launcher.k4cher.campo.reading.ReadingsPage
import com.supernova.launcher.k4cher.campo.tasks.Task
import com.supernova.launcher.k4cher.campo.tasks.TasksPage
import com.supernova.launcher.k4cher.usage.HomeUsageLine
import com.supernova.launcher.k4cher.usage.UsageActivity
import com.supernova.launcher.k4cher.campo.notes.Note
import com.supernova.launcher.k4cher.campo.search.Place
import com.supernova.launcher.k4cher.campo.search.PlaceSearchProvider
import com.supernova.launcher.ui.LauncherUiState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

// k4cher CAMPO: the home that stands in for Supernova's workspace and dock
// while CAMPO is on: five pages, calendario, para hoy, INICIO (the clock,
// music and pinned apps), lecturas and widgets (CampoPages). Supernova's
// views stay where they are, hidden under it (coverChrome), so merging
// upstream stays cheap. Taps on an app go through the launcher's own
// launch, so the gate still stands in front of them; on INICIO the
// launcher's touch routing still reads swipes over it (drawer, shade).
class CampoHome private constructor(
    private val activity: FragmentActivity,
    val root: View,
    private val state: StateFlow<LauncherUiState>,
    host: Host,
    drawerHost: CampoDrawer.Host
) {
    // What CAMPO asks of the launcher.
    interface Host {
        fun launch(app: LaunchableApp, anchor: View)
        fun censorRow(app: LaunchableApp): String
        fun pickLevel(app: LaunchableApp)
        fun openAppInfo(app: LaunchableApp)
        fun shortcutMenu(anchor: View, app: LaunchableApp)

        // The widgets page's: the launcher hosts the widgets.
        fun addWidget()
        fun widgetView(appWidgetId: Int): View?
        fun releaseWidget(appWidgetId: Int)

    }

    private val store = CampoStore.get(activity)
    private val focus = FocusStore.get(activity)
    private val home = inflate(R.layout.view_campo_page_home)
    private val clock = CampoClock(activity, home)
    private val music = CampoMusic(activity, home)
    private val apps = CampoApps(activity, home, host) { togglePin(it) }
    private val calendar = CalendarPage(activity, inflate(R.layout.view_campo_page_calendar))
    private val tasks = TasksPage(activity, inflate(R.layout.view_campo_page_tasks))
    private val readings = ReadingsPage(activity, inflate(R.layout.view_campo_page_readings))
    private val widgets = WidgetsPage(activity, inflate(R.layout.view_campo_page_widgets), host)
    private val usage = HomeUsageLine(activity, home)

    // In swipe order; INICIO in the middle.
    val pages = CampoPages(root, listOf(calendar.view, tasks.view, home, readings.view, widgets.view))

    // The drawer over the pages, in the launcher's root so it covers its
    // overlays too.
    val overlays = CampoOverlays(CampoDrawer(activity, root.parent as ViewGroup, state, drawerHost, ::openHere))

    init {
        HomeReadingLine(activity, home)
        // A quick note from INICIO, without leaving it.
        home.findViewById<View>(R.id.campoNoteAdd).setOnClickListener { tasks.notes.write() }
        com.supernova.launcher.k4cher.guard.HomeFocusLine(activity, home)
        com.supernova.launcher.k4cher.notify.HomeHeldLine(activity, home)
        com.supernova.launcher.k4cher.extras.ExtrasRows(activity, widgets.view)
        // A grey left on by a process that died, given back when the guard
        // isn't there to do it.
        if (!com.supernova.launcher.SupernovaAccessibilityService.isRunning()) {
            com.supernova.launcher.k4cher.extras.Grayscale.get(activity).release()
        }
        com.supernova.launcher.k4cher.guard.FocusShortcut.publish(activity)
        pages.onSelected = {
            if (it == CampoPages.READINGS) readings.onShown()
            if (it == CampoPages.TASKS) tasks.onShown()
        }
        applyInsets()
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                clock.calendar.onShown()
                music.media.onShown()
                if (pages.current == CampoPages.READINGS) readings.onShown()
                if (pages.current == CampoPages.TASKS) tasks.onShown()
            }

            // The home seen after 21:00: the day's summary, if turned on.
            override fun onResume(owner: LifecycleOwner) {
                clock.refreshWarmth()
                usage.refresh()
                CentralitaSync.get(activity).sendSummary(force = false)
            }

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

    // What the drawer found that CAMPO opens itself.
    private fun openHere(found: Any?): Boolean {
        when (found) {
            is Task -> {
                pages.show(CampoPages.TASKS, animate = false)
                tasks.edit(found)
            }
            is Note -> {
                pages.show(CampoPages.TASKS, animate = false)
                tasks.notes.open(found)
            }
            is Place -> if (found.id == PlaceSearchProvider.USAGE) UsageActivity.open(activity)
            else -> return false
        }
        return true
    }

    private fun inflate(layout: Int): View =
        LayoutInflater.from(activity).inflate(layout, root as ViewGroup, false)

    // Every page sits clear of the system bars, the dots with them.
    private fun applyInsets() {
        val top = root.paddingTop
        val bottom = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(view.paddingLeft, top + bars.top, view.paddingRight, bottom + bars.bottom)
            insets
        }
    }

    private fun renderApps(ui: LauncherUiState, pins: CampoStore.Snapshot?) {
        if (!ui.loaded || pins == null) return
        val keys = pins.pins ?: CampoPins.defaults(ui.model.items).also(store::setPins)
        val byKey = (ui.apps.filterNot { it.privateSpace } + CampoShortcuts.apps(ui.model.items))
            .associateBy(Gate::keyOf)
        apps.render(keys.mapNotNull(byKey::get), focus::levelOf)
    }

    private fun currentPins(): List<String> =
        store.snapshot.value?.pins ?: CampoPins.defaults(state.value.model.items)

    fun isPinned(app: LaunchableApp): Boolean = Gate.keyOf(app) in currentPins()

    // The drawer menu's row: pin or unpin, whichever it is not.
    fun pinRowLabel(app: LaunchableApp): String =
        activity.getString(if (isPinned(app)) R.string.k4cher_campo_unpin else R.string.k4cher_campo_pin)

    // A shortcut's menu, in INICIO and in the drawer: what an app's has
    // (its level, its info) belongs to the browser that made it, not to it.
    fun shortcutMenu(anchor: View, app: LaunchableApp, remove: (LaunchableApp) -> Unit) {
        CampoDialogs.popupMenu(activity, anchor).apply {
            menu.add(pinRowLabel(app)).setOnMenuItemClickListener { togglePin(app); true }
            menu.add(R.string.k4cher_shortcut_delete).setOnMenuItemClickListener {
                if (isPinned(app)) togglePin(app)
                remove(app)
                true
            }
            show()
        }
    }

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
            activity: FragmentActivity,
            stub: ViewStub,
            state: StateFlow<LauncherUiState>,
            host: Host,
            drawerHost: CampoDrawer.Host
        ): CampoHome? {
            if (!CampoStore.get(activity).enabled()) return null
            return CampoHome(activity, stub.inflate(), state, host, drawerHost)
        }
    }
}
