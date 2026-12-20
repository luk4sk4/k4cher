package com.supernova.launcher.k4cher.campo

import android.view.inputmethod.InputMethodManager
import android.widget.EditText

// k4cher CAMPO: the keyboard up for a field, or away, for the drawer's
// search and the pages' fields alike.
internal object CampoKeyboard {

    fun show(field: EditText) {
        field.requestFocus()
        field.post {
            field.context.getSystemService(InputMethodManager::class.java)
                ?.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    fun hide(field: EditText) {
        field.context.getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(field.windowToken, 0)
        field.clearFocus()
    }
}
