package com.supernova.launcher.k4cher.campo.reading

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

// k4cher CAMPO lecturas: a PDF's pages as bitmaps, drawn by Android's own
// PdfRenderer one at a time on a thread of their own (the renderer allows a
// single open page). Pages are drawn at the width they are shown, never
// wider than MAX_WIDTH nor taller than MAX_RATIO widths, and only the last
// few are kept (an LRU sized to an eighth of the app's heap), so a
// thousand-page PDF costs no more memory than a ten-page one.
class PdfPages(fd: ParcelFileDescriptor) : AutoCloseable {

    private val thread: ExecutorCoroutineDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val renderer = PdfRenderer(fd)
    private val cache = object : LruCache<Int, Bitmap>(cacheBytes()) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    val count: Int = renderer.pageCount

    // Height over width of the first page: the placeholder for pages not drawn yet.
    val firstRatio: Float = if (count == 0) DEFAULT_RATIO else ratioOf(0)

    fun cached(page: Int, width: Int): Bitmap? = cache.get(page)?.takeIf { it.width == targetWidth(width) }

    suspend fun render(page: Int, width: Int): Bitmap {
        cached(page, width)?.let { return it }
        return withContext(thread) {
            renderer.openPage(page).use { pdfPage ->
                val w = targetWidth(width)
                val ratio = (pdfPage.height.toFloat() / pdfPage.width).coerceIn(MIN_RATIO, MAX_RATIO)
                val bitmap = createBitmap(w, (w * ratio).toInt().coerceAtLeast(1))
                bitmap.eraseColor(Color.WHITE)
                pdfPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }.also { cache.put(page, it) }
    }

    private fun ratioOf(page: Int): Float = renderer.openPage(page).use {
        (it.height.toFloat() / it.width).coerceIn(MIN_RATIO, MAX_RATIO)
    }

    private fun targetWidth(width: Int): Int = width.coerceIn(1, MAX_WIDTH)

    // On the render thread, after any page it is drawing.
    override fun close() {
        cache.evictAll()
        thread.executor.execute { renderer.close() }
        thread.close()
    }

    private companion object {
        const val MAX_WIDTH = 1440
        const val MIN_RATIO = 0.2f
        const val MAX_RATIO = 4f
        const val DEFAULT_RATIO = 1.414f
        const val HEAP_SHARE = 8

        fun cacheBytes(): Int = (Runtime.getRuntime().maxMemory() / HEAP_SHARE).toInt()
    }
}
