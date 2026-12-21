package com.supernova.launcher.k4cher.campo

import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.supernova.launcher.R

// k4cher CAMPO: the five pages side by side, in swipe order, opening on
// INICIO in the middle. Not endless: calendario and widgets are the ends.
//
// The launcher's own touch routing (swipe up for the drawer, down for the
// shade, the feed's edge pull) belongs to INICIO only. A stream that starts
// on any other page, or while sliding toward one, is the pages' own:
// their lists scroll and their rows take long presses (ownsStream).
class CampoPages internal constructor(root: View, pages: List<View>) {

    private val pager: ViewPager2 = root.findViewById(R.id.campoPager)
    private val dots: CampoDots = root.findViewById(R.id.campoDots)
    private var sideStream = false

    // Told each time a page settles into view, by its place.
    var onSelected: ((Int) -> Unit)? = null

    init {
        pager.adapter = Adapter(pages)
        pager.offscreenPageLimit = pages.size - 1
        (pager.getChildAt(0) as? RecyclerView)?.overScrollMode = View.OVER_SCROLL_NEVER
        pager.setCurrentItem(HOME, false)
        val context = root.context
        dots.setColors(COLORS.map(context::getColor).toIntArray())
        dots.setPosition(HOME.toFloat())
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(position: Int, offset: Float, offsetPx: Int) =
                dots.setPosition(position + offset)

            // A jump without a slide (home pressed from an app, while the
            // pages were stopped) may report no scroll at all: settle here.
            override fun onPageSelected(position: Int) {
                if (pager.scrollState == ViewPager2.SCROLL_STATE_IDLE) dots.setPosition(position.toFloat())
                onSelected?.invoke(position)
            }

            override fun onPageScrollStateChanged(state: Int) {
                if (state == ViewPager2.SCROLL_STATE_IDLE) dots.setPosition(pager.currentItem.toFloat())
            }
        })
    }

    val current: Int get() = pager.currentItem

    val isHome: Boolean get() = pager.currentItem == HOME && pager.scrollState == ViewPager2.SCROLL_STATE_IDLE

    // A page by its place, e.g. "para hoy" for a task found in the drawer.
    fun show(page: Int, animate: Boolean) = pager.setCurrentItem(page, animate)

    // Back to INICIO; false when already there, so the caller's own home
    // press or back runs as before.
    fun showHome(animate: Boolean): Boolean {
        if (isHome) return false
        pager.setCurrentItem(HOME, animate)
        return true
    }

    // Whether this event's stream belongs to the pages alone, decided at its
    // press and held until the next one. A press while INICIO is still
    // sliding back in (back or home pressed on a side page) is INICIO's: the
    // slide ends at once, so the swipe down or up right after back works on
    // the first try instead of being read as the pages' own.
    fun ownsStream(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            if (pager.currentItem == HOME && pager.scrollState != ViewPager2.SCROLL_STATE_IDLE) {
                pager.setCurrentItem(HOME, false)
            }
            sideStream = pager.currentItem != HOME
        }
        return sideStream
    }

    // The pages are built once, up front, by CampoHome; each holder only
    // frames its own page, so nothing is ever rebuilt as the pager scrolls.
    private class Adapter(private val pages: List<View>) : RecyclerView.Adapter<Adapter.Holder>() {

        class Holder(val frame: FrameLayout) : RecyclerView.ViewHolder(frame)

        override fun getItemCount(): Int = pages.size

        override fun getItemViewType(position: Int): Int = position

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(
                FrameLayout(parent.context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            )

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val page = pages[position]
            if (page.parent === holder.frame) return
            (page.parent as? ViewGroup)?.removeView(page)
            holder.frame.removeAllViews()
            holder.frame.addView(page, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
    }

    companion object {
        // INICIO's place among the five, in the middle.
        const val TASKS = 1
        const val HOME = 2
        const val READINGS = 3

        private val COLORS = listOf(
            R.color.campo_page_calendar, R.color.campo_page_tasks, R.color.campo_page_home,
            R.color.campo_page_readings, R.color.campo_page_widgets
        )
    }
}
