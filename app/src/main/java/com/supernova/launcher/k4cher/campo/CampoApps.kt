package com.supernova.launcher.k4cher.campo

import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.k4cher.CensorLevel
import com.supernova.launcher.k4cher.Gate
import com.supernova.launcher.k4cher.campo.reading.ReadingApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// k4cher CAMPO: the pinned apps, two columns of white glyph and serif name
// on the apps field. Half-censored apps are dimmed, censored ones more.
internal class CampoApps(
    private val activity: ComponentActivity,
    root: View,
    private val host: CampoHome.Host,
    private val unpin: (LaunchableApp) -> Unit
) {
    private val density = activity.resources.displayMetrics.density
    private val grid: LinearLayout = root.findViewById(R.id.campoApps)
    private val empty: View = root.findViewById(R.id.campoAppsEmpty)
    private val glyphs = mutableMapOf<String, Drawable?>()
    private var shown: List<Pair<LaunchableApp, CensorLevel>>? = null

    init {
        root.findViewById<View>(R.id.campoAppsField).background =
            FieldDrawable(BLUR_DP * density, CORNER_DP * density).apply {
                setColors(intArrayOf(activity.getColor(R.color.campo_app_field)))
            }
    }

    fun render(apps: List<LaunchableApp>, levelOf: (String) -> CensorLevel) {
        val next = apps.map { it to Gate.shownLevel(activity, it.packageName, levelOf(it.packageName)) }
        if (next == shown) return
        shown = next
        grid.removeAllViews()
        empty.visibility = if (apps.isEmpty()) View.VISIBLE else View.GONE
        next.chunked(COLUMNS).forEach { pair ->
            val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { (app, level) -> row.addView(cell(app, level), cellParams()) }
            if (pair.size < COLUMNS) row.addView(View(activity), cellParams())
            grid.addView(row)
        }
        loadGlyphs(apps)
    }

    private fun cellParams() = LinearLayout.LayoutParams(0, (ROW_DP * density).toInt(), 1f)

    private fun cell(app: LaunchableApp, level: CensorLevel): View {
        val icon = ImageView(activity).apply {
            tag = Gate.keyOf(app)
            setImageDrawable(glyphs[Gate.keyOf(app)])
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val name = TextView(activity).apply {
            text = app.label
            setTextColor(activity.getColor(R.color.campo_ink))
            textSize = NAME_SP
            typeface = android.graphics.Typeface.SERIF
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding((GAP_DP * density).toInt(), 0, 0, 0)
        }
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = when (level) {
                CensorLevel.FREE -> 1f
                CensorLevel.HALF -> HALF_ALPHA
                CensorLevel.CENSORED -> CENSORED_ALPHA
            }
            contentDescription = Gate.spokenLabel(activity, app.label, level)
            setBackgroundResource(android.R.drawable.list_selector_background)
            val size = (ICON_DP * density).toInt()
            addView(icon, LinearLayout.LayoutParams(size, size))
            addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            setOnClickListener { host.launch(app, this) }
            setOnLongClickListener {
                showMenu(this, app)
                true
            }
        }
    }

    private fun showMenu(anchor: View, app: LaunchableApp) {
        CampoDialogs.popupMenu(activity, anchor).apply {
            menu.add(R.string.k4cher_campo_unpin).setOnMenuItemClickListener { unpin(app); true }
            menu.add(host.censorRow(app)).setOnMenuItemClickListener { host.pickLevel(app); true }
            menu.add(ReadingApps.rowLabel(activity, app.packageName)).setOnMenuItemClickListener {
                ReadingApps.toggle(activity, app.packageName)
                true
            }
            menu.add(R.string.app_info).setOnMenuItemClickListener { host.openAppInfo(app); true }
            show()
        }
    }

    // Read once per app and kept: the glyphs fill in as they come.
    private fun loadGlyphs(apps: List<LaunchableApp>) {
        val missing = apps.filter { Gate.keyOf(it) !in glyphs }
        if (missing.isEmpty()) return
        activity.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                missing.associate { Gate.keyOf(it) to CampoGlyphs.load(activity, it) }
            }
            glyphs.putAll(loaded)
            loaded.forEach { (key, glyph) -> grid.findViewWithTag<ImageView>(key)?.setImageDrawable(glyph) }
        }
    }

    private companion object {
        const val COLUMNS = 2
        const val ROW_DP = 54f
        const val ICON_DP = 40f
        const val GAP_DP = 6f
        const val NAME_SP = 20f
        const val HALF_ALPHA = 0.7f
        const val CENSORED_ALPHA = 0.45f
        const val BLUR_DP = 6f
        const val CORNER_DP = 6f
    }
}
