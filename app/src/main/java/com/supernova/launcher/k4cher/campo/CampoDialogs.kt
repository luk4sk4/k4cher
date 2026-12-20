package com.supernova.launcher.k4cher.campo

import android.content.Context
import android.util.TypedValue
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R

// k4cher CAMPO: a dialog opened from CAMPO comes on CAMPO's dark ground
// whatever the phone's light or dark mode, the way its pages do. Where the
// launcher draws the dim behind dialogs itself, so does this one.
object CampoDialogs {

    fun builder(context: Context): MaterialAlertDialogBuilder {
        val value = TypedValue()
        val dialogTheme = com.google.android.material.R.attr.materialAlertDialogTheme
        val drawnDim = context.theme.resolveAttribute(dialogTheme, value, true) &&
            value.resourceId == R.style.ThemeOverlay_Supernova_Dialog_DrawnDim
        val overlay = if (drawnDim) R.style.ThemeOverlay_Campo_Dialog_DrawnDim else R.style.ThemeOverlay_Campo_Dialog
        return MaterialAlertDialogBuilder(context, overlay)
    }
}
