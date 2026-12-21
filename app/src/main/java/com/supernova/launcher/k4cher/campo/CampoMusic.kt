package com.supernova.launcher.k4cher.campo

import android.view.View
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.supernova.launcher.R
import com.supernova.launcher.feed.MediaCardSource

// k4cher CAMPO: one line of music under the clock, "title · artist" with
// previous, pause or play, and next. Gone when nothing is playing.
internal class CampoMusic(private val activity: ComponentActivity, root: View) {

    private val strip: View = root.findViewById(R.id.campoMusic)
    private val text: TextView = root.findViewById(R.id.campoMusicText)
    private val play: TextView = root.findViewById(R.id.campoMusicPlay)
    private var current: MediaCardSource.MediaState? = null

    val media = MediaCardSource(activity)

    init {
        val density = activity.resources.displayMetrics.density
        strip.background = FieldDrawable(BLUR_DP * density, CORNER_DP * density).apply {
            setColors(intArrayOf(activity.getColor(R.color.campo_music_field)))
        }
        play.setOnClickListener {
            val state = current ?: return@setOnClickListener
            runCatching {
                if (state.isPlaying) state.controller.transportControls.pause()
                else state.controller.transportControls.play()
            }
        }
        root.findViewById<View>(R.id.campoMusicPrev).setOnClickListener {
            current?.let { runCatching { it.controller.transportControls.skipToPrevious() } }
        }
        root.findViewById<View>(R.id.campoMusicNext).setOnClickListener {
            current?.let { runCatching { it.controller.transportControls.skipToNext() } }
        }
    }

    fun render(state: MediaCardSource.MediaState?) {
        current = state
        strip.visibility = if (state == null) View.GONE else View.VISIBLE
        if (state == null) return
        text.text = listOf(state.title, state.artist).filter { it.isNotBlank() }.joinToString(" · ")
        play.setText(if (state.isPlaying) R.string.k4cher_campo_glyph_pause else R.string.k4cher_campo_glyph_play)
        play.contentDescription = activity.getString(
            if (state.isPlaying) R.string.k4cher_campo_pause else R.string.k4cher_campo_play
        )
    }

    private companion object {
        const val BLUR_DP = 3f
        const val CORNER_DP = 6f
    }
}
