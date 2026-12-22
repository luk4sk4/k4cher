package com.supernova.launcher.k4cher.guard

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import com.supernova.launcher.R

// k4cher: the time left of a session, small in a corner over the app, on an
// accessibility overlay (no "draw over other apps" permission needed). It
// never takes a touch: taps go through to the app under it. Minutes while
// there are some, then seconds in the last one; and half a minute before
// the end, a word that the app is about to close.
class SessionOverlay(private val service: AccessibilityService) {

    private val windows = service.getSystemService(WindowManager::class.java)
    private val density = service.resources.displayMetrics.density
    private var view: TextView? = null

    // The session end last warned about, so it is said once.
    private var warned = 0L

    fun show(packageName: String, endMs: Long) {
        val left = ((endMs - System.currentTimeMillis()) / SECOND_MS).coerceAtLeast(0)
        if (left in 1..WARN_S && warned != endMs) {
            warned = endMs
            val label = GateIntents.label(service, packageName)
            Toast.makeText(
                service, service.getString(R.string.k4cher_guard_closes_soon, label, left.toInt()), Toast.LENGTH_LONG
            ).show()
        }
        val text = if (left >= MINUTE_S) {
            service.getString(R.string.k4cher_duration_m, ((left + MINUTE_S - 1) / MINUTE_S).toInt())
        } else {
            service.getString(R.string.k4cher_guard_left_seconds, left.toInt())
        }
        (view ?: add())?.text = text
    }

    fun hide() {
        val shown = view ?: return
        view = null
        runCatching { windows?.removeView(shown) }
    }

    private fun add(): TextView? {
        val pad = (PAD_DP * density).toInt()
        val label = TextView(service).apply {
            setTextColor(service.getColor(R.color.campo_ink))
            textSize = TEXT_SP
            letterSpacing = SPACING
            isAllCaps = true
            alpha = ALPHA
            setPadding(pad * 2, pad, pad * 2, pad)
            background = GradientDrawable().apply {
                cornerRadius = CORNER_DP * density
                setColor(ColorUtils.setAlphaComponent(service.getColor(R.color.campo_bg), PLATE_ALPHA))
            }
            importantForAccessibility = TextView.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = (EDGE_DP * density).toInt()
            y = statusBar() + (EDGE_DP * density).toInt()
        }
        return runCatching { windows?.addView(label, params) }.getOrNull()?.let { label.also { view = it } }
    }

    @android.annotation.SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun statusBar(): Int {
        val id = service.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) service.resources.getDimensionPixelSize(id) else (DEFAULT_BAR_DP * density).toInt()
    }

    private companion object {
        const val SECOND_MS = 1_000L
        const val MINUTE_S = 60L
        const val WARN_S = 30L
        const val PAD_DP = 4f
        const val TEXT_SP = 10f
        const val SPACING = 0.18f
        const val ALPHA = 0.85f
        const val CORNER_DP = 10f
        const val PLATE_ALPHA = 0xCC
        const val EDGE_DP = 8f
        const val DEFAULT_BAR_DP = 24f
    }
}
