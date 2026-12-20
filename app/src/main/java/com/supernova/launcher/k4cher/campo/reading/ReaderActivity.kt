package com.supernova.launcher.k4cher.campo.reading

import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ActivityK4cherReaderBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// k4cher CAMPO lecturas: k4cher's own PDF reader. Android's PdfRenderer
// draws the pages (PdfPages), no library in between; the page in view is
// kept as the reader scrolls and leaves, so the next open starts there, and
// the time spent here counts as reading (ReadingClock).
class ReaderActivity : ComponentActivity() {

    private lateinit var binding: ActivityK4cherReaderBinding
    private var pages: PdfPages? = null
    private var item: ReadingItem? = null
    private var page = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(R.color.campo_bg)
        binding = ActivityK4cherReaderBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyInsets()
        ReadingClock(this)
        val id = intent.getStringExtra(EXTRA_ID)
        lifecycleScope.launch {
            val found = ReadingStore.get(this@ReaderActivity).read().items.firstOrNull { it.id == id }
            val opened = found?.let { withContext(Dispatchers.IO) { runCatching { openPages(it) }.getOrNull() } }
            if (found == null || opened == null) {
                binding.readerError.visibility = View.VISIBLE
                return@launch
            }
            item = found
            pages = opened
            binding.readerTitle.text = found.title
            page = found.page.coerceIn(0, (opened.count - 1).coerceAtLeast(0))
            // After the pass that lays it out: a layout asked for inside one is dropped.
            binding.readerPages.doOnLayout { list ->
                list.post { show(opened, list.width - list.paddingLeft - list.paddingRight) }
            }
        }
    }

    private fun openPages(item: ReadingItem): PdfPages {
        val fd = contentResolver.openFileDescriptor(item.uri.toUri(), "r") ?: error("no file")
        return try {
            PdfPages(fd)
        } catch (e: java.io.IOException) {
            fd.close()
            throw e
        } catch (e: SecurityException) {
            fd.close()
            throw e
        }
    }

    private fun show(pages: PdfPages, width: Int) {
        val list = binding.readerPages
        val layout = LinearLayoutManager(this)
        list.layoutManager = layout
        list.adapter = PdfPageAdapter(pages, width, gap() - 1, lifecycleScope)
        layout.scrollToPositionWithOffset(page, 0)
        renderPage()
        savePage()
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                pageInView()?.let {
                    page = it
                    renderPage()
                }
            }

            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) savePage()
            }
        })
    }

    // The page at the top of the reading area, as the reader restores it
    // (its top there); in the gap between two pages, the one below.
    private fun pageInView(): Int? {
        val list = binding.readerPages
        val x = list.width / 2f
        val top = list.paddingTop + 1f
        val child = list.findChildViewUnder(x, top) ?: list.findChildViewUnder(x, top + gap())
        return child?.let(list::getChildAdapterPosition)?.takeIf { it != RecyclerView.NO_POSITION }
    }

    private fun gap(): Int = (GAP_DP * resources.displayMetrics.density).toInt() + 1

    private fun renderPage() {
        val count = pages?.count ?: return
        binding.readerPage.text = getString(
            R.string.k4cher_reader_page, AppFormat.number(this, page + 1), AppFormat.number(this, count)
        )
    }

    private fun savePage() {
        val id = item?.id ?: return
        val count = pages?.count ?: return
        ReadingStore.get(this).editItem(id) { Library.withPage(it, page, count) }
    }

    override fun onPause() {
        super.onPause()
        savePage()
    }

    override fun onDestroy() {
        super.onDestroy()
        binding.readerPages.adapter = null
        pages?.close()
        pages = null
    }

    private fun applyInsets() {
        val title = binding.readerTitle
        val foot = binding.readerPage
        val list = binding.readerPages
        val titleHeight = title.layoutParams.height
        val footHeight = foot.layoutParams.height
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            title.setPadding(title.paddingLeft, bars.top, title.paddingRight, 0)
            title.layoutParams = title.layoutParams.apply { height = titleHeight + bars.top }
            foot.setPadding(0, 0, 0, bars.bottom)
            foot.layoutParams = foot.layoutParams.apply { height = footHeight + bars.bottom }
            list.setPadding(list.paddingLeft, titleHeight + bars.top, list.paddingRight, footHeight + bars.bottom)
            insets
        }
    }

    companion object {
        const val EXTRA_ID = "k4cher.reading.id"
        private const val GAP_DP = 8f
    }
}
