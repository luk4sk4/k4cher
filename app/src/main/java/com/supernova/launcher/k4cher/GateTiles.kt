package com.supernova.launcher.k4cher

import android.content.Context
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// k4cher gate: one free app in the "meanwhile" row, icon over label.
object GateTiles {

    private const val TILE_DP = 76
    private const val ICON_DP = 48
    private const val LABEL_GAP_DP = 6
    private const val LABEL_SP = 12f
    private const val LABEL_COLOR = 0xCCFFFFFF.toInt()

    fun freeTile(context: Context, label: String?, icon: Drawable?, onTap: () -> Unit): View {
        val density = context.resources.displayMetrics.density
        val tile = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                (TILE_DP * density).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT
            )
            isClickable = true
            isFocusable = true
            contentDescription = label
            setOnClickListener { onTap() }
        }
        tile.addView(ImageView(context).apply {
            setImageDrawable(icon)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams((ICON_DP * density).toInt(), (ICON_DP * density).toInt())
        })
        tile.addView(TextView(context).apply {
            text = label
            setTextColor(LABEL_COLOR)
            textSize = LABEL_SP
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setPadding(0, (LABEL_GAP_DP * density).toInt(), 0, 0)
        })
        return tile
    }
}
