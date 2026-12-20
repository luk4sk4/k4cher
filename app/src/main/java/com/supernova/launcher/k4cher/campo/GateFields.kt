package com.supernova.launcher.k4cher.campo

import android.content.Context
import android.view.View
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.CensorLevel

// k4cher CAMPO: the gate's two fields. The outer one is the app's colour
// (rust for a censored app) and cools to grey as the wait runs out; the
// inner core is what breathes.
class GateFields(context: Context, field: View, breath: View, level: CensorLevel) {

    private val start = context.getColor(
        if (level == CensorLevel.CENSORED) R.color.campo_gate_censored else R.color.campo_gate_half
    )
    private val spent = context.getColor(R.color.campo_gate_spent)
    private val density = context.resources.displayMetrics.density
    private val outer = FieldDrawable(OUTER_BLUR_DP * density, CORNER_DP * density).apply {
        setColors(intArrayOf(start))
    }

    init {
        field.background = outer
        breath.background = FieldDrawable(CORE_BLUR_DP * density, CORNER_DP * density).apply {
            setColors(intArrayOf(context.getColor(R.color.campo_gate_core)))
        }
    }

    // [left] of [total] seconds to go: the field eases a second's worth on.
    fun showWait(left: Int, total: Int) {
        val spentShare = if (total <= 0) 1f else 1f - left.toFloat() / total
        outer.animateTo(intArrayOf(CampoWarmth.blend(start, spent, spentShare)), durationMs = STEP_MS)
    }

    private companion object {
        const val OUTER_BLUR_DP = 6f
        const val CORE_BLUR_DP = 14f
        const val CORNER_DP = 6f
        const val STEP_MS = 1_000L
    }
}
