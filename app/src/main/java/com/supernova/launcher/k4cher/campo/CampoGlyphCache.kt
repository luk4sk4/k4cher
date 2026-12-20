package com.supernova.launcher.k4cher.campo

import android.graphics.drawable.Drawable
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.k4cher.Gate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// k4cher CAMPO: the apps' white glyphs (CampoGlyphs) for a list, read off
// the main thread the first time a row asks and kept. [onLoaded] gets the
// app's key once its glyph is in, for the row to bind again.
internal class CampoGlyphCache(
    private val activity: ComponentActivity,
    private val onLoaded: (String) -> Unit
) {
    private val glyphs = HashMap<String, Drawable?>()
    private val loading = HashSet<String>()

    // The glyph, or null while it is read (or when the app has none).
    fun get(app: LaunchableApp): Drawable? {
        val key = Gate.keyOf(app)
        if (glyphs.containsKey(key)) return glyphs[key]?.constantState?.newDrawable()?.mutate()
        if (loading.add(key)) {
            activity.lifecycleScope.launch {
                val glyph = withContext(Dispatchers.IO) { CampoGlyphs.load(activity, app) }
                loading.remove(key)
                glyphs[key] = glyph
                onLoaded(key)
            }
        }
        return null
    }
}
