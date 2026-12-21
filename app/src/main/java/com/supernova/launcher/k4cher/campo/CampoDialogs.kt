package com.supernova.launcher.k4cher.campo

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.PopupMenu
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R
import com.supernova.launcher.ui.theme.ResolvedSurface

// k4cher CAMPO: a dialog opened from CAMPO comes on CAMPO's dark ground
// whatever the phone's light or dark mode, the way its pages do. Where the
// launcher draws the dim behind dialogs itself, so does this one.
object CampoDialogs {

    fun builder(context: Context): MaterialAlertDialogBuilder {
        val drawnDim = themeIs(
            context, com.google.android.material.R.attr.materialAlertDialogTheme,
            R.style.ThemeOverlay_Supernova_Dialog_DrawnDim
        )
        val overlay = if (drawnDim) R.style.ThemeOverlay_Campo_Dialog_DrawnDim else R.style.ThemeOverlay_Campo_Dialog
        return MaterialAlertDialogBuilder(context, overlay)
    }

    // For Supernova's own sheets opened from CAMPO (a new category and its
    // apps): their layouts name day/night colours outright, so the context
    // takes the night ones whatever the phone's mode, and CAMPO's plate and
    // ink over them. Supernova off CAMPO keeps its own context.
    fun sheetContext(context: Context): Context {
        val drawnDim = themeIs(
            context, com.google.android.material.R.attr.bottomSheetDialogTheme,
            R.style.ThemeOverlay_Supernova_BottomSheet_DrawnDim
        )
        val overlay = if (drawnDim) R.style.ThemeOverlay_Campo_Sheets_DrawnDim else R.style.ThemeOverlay_Campo_Sheets
        val base = (context as? Activity)?.let {
            runCatching { it.packageManager.getActivityInfo(it.componentName, 0).themeResource }.getOrNull()
        } ?: 0
        return NightSheets(context, intArrayOf(base, overlay).filter { it != 0 })
    }

    // The night resources, with a theme built on them from its styles: a
    // copy of the activity's own theme (setTo) cannot cross to them and
    // left attributes the sheet's text fields need unresolved.
    private class NightSheets(base: Context, private val styles: List<Int>) : ContextThemeWrapper(base, 0) {

        private val nightTheme: Resources.Theme by lazy {
            resources.newTheme().apply { styles.forEach { applyStyle(it, true) } }
        }

        init {
            applyOverrideConfiguration(
                Configuration(base.resources.configuration).apply {
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
                }
            )
        }

        override fun getTheme(): Resources.Theme = nightTheme
    }

    // A menu opened from CAMPO (an app's long press): its dialogs' plate
    // and ink, whatever the launcher's own popup style says.
    fun popupSurface(context: Context): ResolvedSurface {
        val ink = context.getColor(R.color.campo_ink)
        return ResolvedSurface(
            surface = context.getColor(R.color.campo_dialog), text = ink, accent = ink,
            cornerRadiiDp = null, textPicked = true
        )
    }

    // A short menu of CAMPO's own (a pinned app, a widget, a reading):
    // Android's popup menu on the same plate and ink.
    fun popupMenu(context: Context, anchor: View): PopupMenu =
        PopupMenu(ContextThemeWrapper(context, R.style.ThemeOverlay_Campo_PopupMenu), anchor)

    private fun themeIs(context: Context, attr: Int, style: Int): Boolean {
        val value = TypedValue()
        return context.theme.resolveAttribute(attr, value, true) && value.resourceId == style
    }
}
