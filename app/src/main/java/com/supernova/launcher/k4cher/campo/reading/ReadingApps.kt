package com.supernova.launcher.k4cher.campo.reading

import android.content.Context
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoStore

// k4cher CAMPO lecturas: the "app de lectura" mark an app's menu sets (in
// the drawer and on INICIO). Today's time in a marked app counts as reading,
// as the time in k4cher's own readers does, and cools the clock field.
object ReadingApps {

    fun rowLabel(context: Context, packageName: String): String = context.getString(
        if (CampoStore.get(context).isReadingApp(packageName)) R.string.k4cher_reading_app_off
        else R.string.k4cher_reading_app_on
    )

    fun toggle(context: Context, packageName: String) {
        val store = CampoStore.get(context)
        store.setReadingApp(packageName, !store.isReadingApp(packageName))
    }
}
