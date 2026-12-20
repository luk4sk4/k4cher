package com.supernova.launcher.k4cher.campo.drawer

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.FieldDrawable

// k4cher CAMPO drawer: the drawer's groups as soft fields of colour, two
// to a row, each with its name and how many apps it holds, then "+ nueva
// categoría". The chosen one stays bright and the rest dim while it
// filters the list; tapping it again lets go.
internal class CategoryFields(
    private val context: Context,
    private val onPick: (String?) -> Unit,
    private val onNew: () -> Unit
) {
    private val density = context.resources.displayMetrics.density
    val view = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private var shown: DrawerRow.Categories? = null

    fun bind(row: DrawerRow.Categories) {
        if (row == shown) return
        shown = row
        view.removeAllViews()
        row.categories.chunked(COLUMNS).forEachIndexed { line, pair ->
            val strip = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { column, category ->
                val index = line * COLUMNS + column
                strip.addView(field(category, index, row.selected), cellParams(column))
            }
            if (pair.size < COLUMNS) strip.addView(View(context), cellParams(1))
            view.addView(strip, rowParams())
        }
        view.addView(newField(), rowParams())
    }

    private fun cellParams(column: Int) = LinearLayout.LayoutParams(0, dp(FIELD_DP), 1f).apply {
        if (column > 0) marginStart = dp(GAP_DP)
    }

    private fun rowParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(GAP_DP) }

    private fun field(category: Category, index: Int, selected: String?): View {
        val name = TextView(context).apply {
            text = category.name
            typeface = Typeface.SERIF
            textSize = NAME_SP
            setTextColor(context.getColor(R.color.campo_ink))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val count = TextView(context).apply {
            text = AppFormat.number(context, category.count)
            textSize = COUNT_SP
            alpha = COUNT_ALPHA
            setTextColor(context.getColor(R.color.campo_ink))
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            setPadding(dp(PAD_DP), 0, dp(PAD_DP), dp(PAD_DP))
            background = FieldDrawable(BLUR_DP * density, CORNER_DP * density).apply {
                setColors(intArrayOf(context.getColor(COLORS[index % COLORS.size])))
            }
            alpha = if (selected == null || selected == category.id) 1f else DIM_ALPHA
            addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(count)
            isSelected = selected == category.id
            contentDescription = context.getString(R.string.k4cher_drawer_category_desc, category.name, count.text)
            setOnClickListener { onPick(if (selected == category.id) null else category.id) }
        }
    }

    private fun newField(): View = FrameLayout(context).apply {
        addView(
            TextView(context).apply {
                setText(R.string.k4cher_drawer_new_category)
                typeface = Typeface.SERIF
                textSize = NEW_SP
                alpha = NEW_ALPHA
                setTextColor(context.getColor(R.color.campo_ink))
                setBackgroundResource(R.drawable.campo_dashed)
                setPadding(dp(PAD_DP), dp(NEW_PAD_DP), dp(PAD_DP), dp(NEW_PAD_DP))
                setOnClickListener { onNew() }
            },
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        )
    }

    private fun dp(value: Float): Int = (value * density).toInt()

    private companion object {
        const val COLUMNS = 2
        const val FIELD_DP = 62f
        const val GAP_DP = 8f
        const val PAD_DP = 12f
        const val NEW_PAD_DP = 9f
        const val NAME_SP = 19f
        const val COUNT_SP = 11f
        const val NEW_SP = 16f
        const val COUNT_ALPHA = 0.75f
        const val NEW_ALPHA = 0.65f
        const val DIM_ALPHA = 0.4f
        const val BLUR_DP = 4f
        const val CORNER_DP = 6f
        val COLORS = listOf(
            R.color.campo_category_1, R.color.campo_category_2, R.color.campo_category_3,
            R.color.campo_category_4, R.color.campo_category_5, R.color.campo_category_6
        )
    }
}
