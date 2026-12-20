package com.supernova.launcher.k4cher.campo.reading

import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// k4cher CAMPO lecturas: the reader's pages one under another, each drawn
// off the main thread as it comes into view. A page that scrolls away
// before it is drawn is never drawn; one drawn already comes from the cache.
internal class PdfPageAdapter(
    private val pages: PdfPages,
    private val pageWidth: Int,
    private val gap: Int,
    private val scope: CoroutineScope
) : RecyclerView.Adapter<PdfPageAdapter.Holder>() {

    class Holder(val image: ImageView) : RecyclerView.ViewHolder(image) {
        var job: Job? = null
    }

    override fun getItemCount(): Int = pages.count

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(
            ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.FIT_XY
                setBackgroundColor(PLACEHOLDER)
                layoutParams = RecyclerView.LayoutParams(pageWidth, (pageWidth * pages.firstRatio).toInt()).apply {
                    bottomMargin = gap
                }
            }
        )

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.job?.cancel()
        holder.image.contentDescription = (position + 1).toString()
        val ready = pages.cached(position, pageWidth)
        holder.image.setImageBitmap(ready)
        ready?.let { fit(holder, it.height * pageWidth / it.width) }
        if (ready != null) return
        holder.job = scope.launch {
            val bitmap = pages.render(position, pageWidth)
            if (holder.bindingAdapterPosition == position) {
                holder.image.setImageBitmap(bitmap)
                fit(holder, bitmap.height * pageWidth / bitmap.width)
            }
        }
    }

    override fun onViewRecycled(holder: Holder) {
        holder.job?.cancel()
        holder.job = null
        holder.image.setImageDrawable(null)
    }

    private fun fit(holder: Holder, height: Int) {
        val params = holder.image.layoutParams
        if (params.height == height) return
        params.height = height
        holder.image.layoutParams = params
    }

    private companion object {
        // A page not drawn yet: a faint sheet on the dark ground.
        const val PLACEHOLDER = 0x14F4EFE8
    }
}
