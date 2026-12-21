package com.supernova.launcher.k4cher.campo.drawer

import android.content.Intent
import android.graphics.Typeface
import android.provider.ContactsContract
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.supernova.launcher.R
import com.supernova.launcher.data.DrawerGroup
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.campo.CampoGlyphCache
import com.supernova.launcher.k4cher.campo.CampoKeyboard
import com.supernova.launcher.k4cher.campo.CampoSheetFrame
import com.supernova.launcher.k4cher.campo.reading.ReadingStore
import com.supernova.launcher.k4cher.campo.notes.Note
import com.supernova.launcher.k4cher.campo.notes.NoteStore
import com.supernova.launcher.k4cher.campo.search.NoteSearchProvider
import com.supernova.launcher.k4cher.campo.search.PlaceSearchProvider
import com.supernova.launcher.k4cher.campo.search.ReadingSearchProvider
import com.supernova.launcher.k4cher.campo.search.TaskSearchProvider
import com.supernova.launcher.k4cher.campo.tasks.TaskStore
import com.supernova.launcher.runLogged
import com.supernova.launcher.search.AppSearchProvider
import com.supernova.launcher.search.ContactSearchProvider
import com.supernova.launcher.search.SearchOrchestrator
import com.supernova.launcher.search.SearchResult
import com.supernova.launcher.search.WebEngine
import com.supernova.launcher.ui.LauncherUiState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

// k4cher CAMPO: every app, in CAMPO's look, standing in for Supernova's
// drawer while CAMPO is on (diseno/conceptos/campo-pila.html, row 2). It
// slides up over the home. Without a query: the drawer's groups as
// coloured fields that filter the list, "+ nueva categoría" (Supernova's
// own new-group sheet) and every app a to z. Typing searches everything
// with Supernova's orchestrator: apps, k4cher's own screens, CAMPO's
// tasks, notes and readings, contacts and the web.
class CampoDrawer internal constructor(
    private val activity: FragmentActivity,
    container: ViewGroup,
    private val state: StateFlow<LauncherUiState>,
    private val host: Host,
    // Something found that CAMPO opens itself (a task on "para hoy", one of
    // k4cher's screens); false when it is not one of those.
    private val openHere: (Any?) -> Boolean
) {
    // What the drawer asks of the launcher.
    interface Host {
        fun launch(app: LaunchableApp, anchor: View)
        fun appMenu(anchor: View, app: LaunchableApp)
        fun newCategory()
        fun chooseApps(group: DrawerGroup)
        fun visibleApps(): List<LaunchableApp>
        fun searchableApps(): List<LaunchableApp>
        fun groups(): List<DrawerGroup>
        fun appsIn(group: DrawerGroup): List<LaunchableApp>
        fun launchCounts(): Map<String, Int>
        fun openWeb(url: String): Boolean
    }

    private val root: CampoSheetFrame = LayoutInflater.from(activity)
        .inflate(R.layout.view_campo_drawer, container, false) as CampoSheetFrame
    private val field: EditText = root.findViewById(R.id.campoDrawerSearch)
    private val clear: View = root.findViewById(R.id.campoDrawerClear)
    private val list: RecyclerView = root.findViewById(R.id.campoDrawerList)
    private val focus = FocusStore.get(activity)
    private val tasks = TaskStore.get(activity)
    private val readings = ReadingStore.get(activity)
    private val notes = NoteStore.get(activity)
    private val actions = Actions()
    private val glyphs: CampoGlyphCache = CampoGlyphCache(activity) { adapter.glyphLoaded(it) }
    private val adapter: DrawerAdapter =
        DrawerAdapter(actions, glyphs::get, focus::levelOf) { FoundWords.of(activity, it) }
    private val orchestrator = SearchOrchestrator(
        immediateProviders = listOf(
            AppSearchProvider(host::searchableApps, host::launchCounts),
            TaskSearchProvider { tasks.tasks.value.orEmpty() },
            ReadingSearchProvider(
                { readings.snapshot.value?.items.orEmpty() },
                { readings.snapshot.value?.posts.orEmpty() },
                { readings.snapshot.value?.feeds.orEmpty() }
            ),
            PlaceSearchProvider { FoundWords.places(activity) },
            NoteSearchProvider { notes.notes.value.orEmpty() }
        ),
        asyncProviders = listOf(ContactSearchProvider(activity)),
        scope = activity.lifecycleScope
    )
    private var category: String? = null
    private var shown: List<DrawerRow> = emptyList()

    var isOpen = false
        private set

    init {
        root.elevation = ELEVATION_DP * activity.resources.displayMetrics.density
        root.scroller = list
        root.onClose = { close() }
        container.addView(root, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        list.layoutManager = LinearLayoutManager(activity)
        list.itemAnimator = null
        list.adapter = adapter
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(view: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) CampoKeyboard.hide(field)
            }
        })
        field.hint = SpannableString(field.hint).apply {
            setSpan(StyleSpan(Typeface.ITALIC), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        field.doAfterTextChanged { refresh() }
        field.setOnEditorActionListener { _, action, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (action == EditorInfo.IME_ACTION_GO || enter) openFirst()
            action == EditorInfo.IME_ACTION_GO || event?.keyCode == KeyEvent.KEYCODE_ENTER
        }
        clear.setOnClickListener { field.text.clear() }
        applyInsets()
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { state.collect { if (isOpen && query().isEmpty()) browse() } }
                launch {
                    focus.levelChanges.drop(1).collect { adapter.notifyItemRangeChanged(0, adapter.itemCount) }
                }
            }
        }
    }

    private fun query(): String = field.text?.toString().orEmpty().trim()

    // Clear of the system bars, and of the keyboard: the window does not
    // resize for it.
    private fun applyInsets() {
        val content = root.findViewById<View>(R.id.campoDrawerContent)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            content.setPadding(content.paddingLeft, bars.top, content.paddingRight, maxOf(bars.bottom, ime))
            insets
        }
    }

    fun open(forSearch: Boolean) {
        if (!isOpen) {
            isOpen = true
            category = null
            field.text.clear()
            refresh()
            list.scrollToPosition(0)
            root.visibility = View.VISIBLE
            val height = root.height.takeIf { it > 0 } ?: activity.resources.displayMetrics.heightPixels
            root.translationY = height.toFloat()
            root.animate().translationY(0f).setDuration(OPEN_MS).setInterpolator(EASE_OUT).start()
            ViewCompat.requestApplyInsets(root)
        }
        if (forSearch) CampoKeyboard.show(field)
    }

    fun close(animate: Boolean = true) {
        if (!isOpen) return
        isOpen = false
        orchestrator.cancel()
        CampoKeyboard.hide(field)
        root.animate().cancel()
        if (!animate) {
            root.visibility = View.GONE
            root.translationY = 0f
            return
        }
        root.animate().translationY(root.height.toFloat()).setDuration(CLOSE_MS).setInterpolator(EASE_IN)
            .withEndAction {
                if (!isOpen) root.visibility = View.GONE
            }
            .start()
    }

    // Back: a query or a category goes first, then the drawer.
    fun back() {
        when {
            query().isNotEmpty() -> field.text.clear()
            category != null -> {
                category = null
                browse()
            }
            else -> close()
        }
    }

    private fun refresh() {
        val query = query()
        clear.visibility = if (query.isEmpty()) View.GONE else View.VISIBLE
        if (query.isEmpty()) {
            orchestrator.cancel()
            browse()
        } else {
            orchestrator.search(query) { results -> show(DrawerRows.results(results, query)) }
        }
    }

    private fun browse() {
        val groups = host.groups()
        val categories = groups.map { Category(it.id, it.name, host.appsIn(it).size) }
        val chosen = groups.firstOrNull { it.id == category }
        if (chosen == null) category = null
        val apps = chosen?.let(host::appsIn) ?: host.visibleApps()
        show(DrawerRows.browse(categories, categories.firstOrNull { it.id == category }, apps))
    }

    private fun show(rows: List<DrawerRow>) {
        shown = rows
        adapter.submitList(rows)
    }

    private fun openFirst() {
        when (val row = DrawerRows.firstOpenable(shown)) {
            is DrawerRow.App -> actions.openApp(list, row.app)
            is DrawerRow.Found -> actions.openFound(row.result)
            else -> Unit
        }
    }

    private inner class Actions : DrawerActions {
        override fun openApp(view: View, app: LaunchableApp) {
            host.launch(app, view)
            // Gone once the app is in front, so home comes back to INICIO.
            root.postDelayed({ close(animate = false) }, LAUNCH_CLOSE_MS)
        }

        override fun appMenu(view: View, app: LaunchableApp) {
            CampoKeyboard.hide(field)
            host.appMenu(view, app)
        }

        override fun pickCategory(id: String?) {
            category = id
            browse()
        }

        override fun newCategory() {
            CampoKeyboard.hide(field)
            host.newCategory()
        }

        override fun chooseApps(id: String) {
            CampoKeyboard.hide(field)
            host.groups().firstOrNull { it.id == id }?.let(host::chooseApps)
        }

        override fun openFound(result: SearchResult.Extra) {
            val found = result.payload
            if (found is com.supernova.launcher.k4cher.campo.tasks.Task || found is Note) close()
            if (!openHere(found)) FoundWords.open(activity, found)
            if (isOpen) root.postDelayed({ close(animate = false) }, LAUNCH_CLOSE_MS)
        }

        override fun openContact(result: SearchResult.Contact) {
            val uri = ContactsContract.Contacts.getLookupUri(result.contactId, result.lookupKey)
            runLogged("open contact") { activity.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            root.postDelayed({ close(animate = false) }, LAUNCH_CLOSE_MS)
        }

        override fun searchWeb(query: String) {
            if (host.openWeb(WebEngine.of(state.value.prefs).searchUrl(query))) {
                root.postDelayed({ close(animate = false) }, LAUNCH_CLOSE_MS)
            }
        }
    }

    private companion object {
        const val ELEVATION_DP = 15f
        const val OPEN_MS = 260L
        const val CLOSE_MS = 200L
        const val LAUNCH_CLOSE_MS = 400L
        val EASE_OUT = android.view.animation.DecelerateInterpolator(2f)
        val EASE_IN = android.view.animation.AccelerateInterpolator(1.5f)
    }
}
