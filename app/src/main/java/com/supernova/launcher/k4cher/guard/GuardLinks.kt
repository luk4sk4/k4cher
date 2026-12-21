package com.supernova.launcher.k4cher.guard

import android.widget.TextView
import com.supernova.launcher.R

// k4cher: the guard cards' way on (a paracaídas, "alargar"), drawn as CAMPO
// draws a word to tap: serif italics on an underline, with a faint press.
// When there is none left it stays as a quiet line in the same place, with
// no underline and nothing to tap, so the card keeps its shape.
object GuardLinks {

    private const val QUIET = 0.6f
    private const val WAITING = 0.45f

    // [link] null: none left, [none] is said instead. [waiting]: there but
    // not yet ready (alargar's reason and wait), dimmed.
    fun render(view: TextView, link: String?, none: String, waiting: Boolean = false, onClick: () -> Unit) {
        val on = link != null
        view.text = link ?: none
        view.setBackgroundResource(if (on) R.drawable.campo_underline else 0)
        view.isClickable = on
        view.isEnabled = on
        view.alpha = when {
            !on -> QUIET
            waiting -> WAITING
            else -> 1f
        }
        view.setOnClickListener(if (on) ({ onClick() }) else null)
    }
}
