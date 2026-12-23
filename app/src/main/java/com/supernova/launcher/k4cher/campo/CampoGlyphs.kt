package com.supernova.launcher.k4cher.campo

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.UserManager
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import com.supernova.launcher.appGraph
import com.supernova.launcher.data.GalleryIconCodec
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.ThemedGlyph
import com.supernova.launcher.data.ThemedIconPainter
import kotlinx.coroutines.flow.first

// k4cher CAMPO: an app's icon as a white glyph on nothing, the way Supernova
// draws themed icons (its shipped monochrome layer, else one read off its
// picture, else CampoInk's) without the plate. Off the main thread: it
// reads pixels.
object CampoGlyphs {

    suspend fun load(context: Context, app: LaunchableApp): Drawable? = runCatching {
        val icon = shortcutIcon(context, app) ?: appIcon(context, app) ?: return null
        val painter = ThemedIconPainter(context.resources, Color.TRANSPARENT, Color.WHITE)
        val themed = painter.themedLayer(icon) { pixels, width, height ->
            ThemedGlyph.forApp(pixels, width, height, body = false)?.let { CampoInk.clean(it, width, height) }
                ?: CampoInk.of(pixels, width, height)
        } ?: painter.tintedCopy(icon)
        // The glyph layer alone: the masked plate drew as a dark disc.
        evenSize(context, (themed as? AdaptiveIconDrawable)?.foreground ?: themed)
    }.getOrNull()

    // Every glyph at one size: apps draw theirs anywhere from a small mic
    // to a full square, which looked uneven in a list. Its drawn part is
    // scaled so its longer side spans GLYPH_SHARE of the square, centred.
    private fun evenSize(context: Context, glyph: Drawable): Drawable {
        val size = CANVAS_PX
        val read = createBitmap(size, size)
        glyph.setBounds(0, 0, size, size)
        glyph.draw(Canvas(read))
        val bounds = inkBounds(read) ?: return glyph
        val side = maxOf(bounds.width(), bounds.height()).toFloat()
        val scale = size * GLYPH_SHARE / side
        val (w, h) = bounds.width() * scale to bounds.height() * scale
        val target = RectF((size - w) / 2f, (size - h) / 2f, (size + w) / 2f, (size + h) / 2f)
        val drawn = createBitmap(size, size)
        Canvas(drawn).drawBitmap(read, bounds, target, Paint(Paint.FILTER_BITMAP_FLAG))
        read.recycle()
        return drawn.toDrawable(context.resources)
    }

    // The box around a picture's visible pixels; null when there are none.
    private fun inkBounds(picture: Bitmap): Rect? {
        val size = picture.width
        val pixels = IntArray(size * size).also { picture.getPixels(it, 0, size, 0, 0, size, size) }
        val box = Rect(size, size, 0, 0)
        for (i in pixels.indices) {
            if (pixels[i] ushr ALPHA_SHIFT < VISIBLE) continue
            val (x, y) = i % size to i / size
            box.set(minOf(box.left, x), minOf(box.top, y), maxOf(box.right, x + 1), maxOf(box.bottom, y + 1))
        }
        return box.takeIf { !it.isEmpty }
    }

    private const val CANVAS_PX = 192
    private const val GLYPH_SHARE = 0.46f
    private const val ALPHA_SHIFT = 24
    private const val VISIBLE = 40

    // A shortcut's own picture (the web page's), kept when it was added;
    // without one it takes its app's.
    private suspend fun shortcutIcon(context: Context, app: LaunchableApp): Drawable? {
        if (!CampoShortcuts.isShortcut(app)) return null
        val items = context.appGraph.repository.modelFlow.first().items
        return CampoShortcuts.itemOf(app, items)?.iconBase64
            ?.let(GalleryIconCodec::decode)?.toDrawable(context.resources)
    }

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
