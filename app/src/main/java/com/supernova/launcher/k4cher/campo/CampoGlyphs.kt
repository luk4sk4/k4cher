package com.supernova.launcher.k4cher.campo

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.UserManager
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.ThemedGlyph
import com.supernova.launcher.data.ThemedIconPainter

// k4cher CAMPO: an app's icon as a white glyph on nothing, the way Supernova
// draws themed icons (its shipped monochrome layer, else one read off its
// picture) without the plate. Off the main thread: it reads pixels.
object CampoGlyphs {

    fun load(context: Context, app: LaunchableApp): Drawable? = runCatching {
        val icon = appIcon(context, app) ?: return null
        val painter = ThemedIconPainter(context.resources, Color.TRANSPARENT, Color.WHITE)
        val themed = painter.themedLayer(icon, ThemedGlyph::forApp) ?: painter.tintedCopy(icon)
        // The glyph layer alone: the masked plate drew as a dark disc.
        (themed as? AdaptiveIconDrawable)?.foreground ?: themed
    }.getOrNull()

    private fun appIcon(context: Context, app: LaunchableApp): Drawable? {
        val user = context.getSystemService(UserManager::class.java).getUserForSerialNumber(app.userSerial)
        val listed = user?.let {
            context.getSystemService(LauncherApps::class.java)
                .getActivityList(app.packageName, it)
                .firstOrNull { info -> info.componentName.className == app.className }
        }
        // k4cher's own Settings entry is not a launcher activity of its own.
        return listed?.getIcon(0)
            ?: runCatching {
                context.packageManager.getActivityIcon(ComponentName(app.packageName, app.className))
            }.getOrNull()
    }
}
