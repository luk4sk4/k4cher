package com.supernova.launcher.k4cher.campo.drawer

import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.k4cher.CensorLevel
import com.supernova.launcher.k4cher.Gate
import com.supernova.launcher.k4cher.GatePolicy
import com.supernova.launcher.search.SearchResult

// What the drawer's rows ask of it.
internal interface DrawerActions {
    fun openApp(view: View, app: LaunchableApp)
    fun appMenu(view: View, app: LaunchableApp)
    fun pickCategory(id: String?)
    fun newCategory()
    fun chooseApps(id: String)
    fun openFound(result: SearchResult.Extra)
    fun openContact(result: SearchResult.Contact)
    fun searchWeb(query: String)
}

// k4cher CAMPO drawer: the rows of DrawerRows on screen. Apps are a white
// glyph and a serif name, half-censored ones dimmed and censored ones
// more so, as on INICIO; the other hits keep the same row with a small
// word at its end.
internal class DrawerAdapter(
    private val actions: DrawerActions,
    private val glyph: (LaunchableApp) -> android.graphics.drawable.Drawable?,
    private val levelOf: (String) -> CensorLevel,
    private val describe: (SearchResult.Extra) -> String?
) : ListAdapter<DrawerRow, RecyclerView.ViewHolder>(Same) {

    // The app whose glyph just came in, bound again.
    fun glyphLoaded(key: String) {
        currentList.forEachIndexed { index, row ->
            if (row is DrawerRow.App && Gate.keyOf(row.app) == key) notifyItemChanged(index)
        }
    }

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is DrawerRow.Label -> TYPE_LABEL
        is DrawerRow.Categories -> TYPE_CATEGORIES
        is DrawerRow.Letter -> TYPE_LETTER
        DrawerRow.Legend -> TYPE_LEGEND
        else -> TYPE_ROW
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val context = parent.context
        return when (viewType) {
            TYPE_CATEGORIES -> CategoriesHolder(CategoryFields(context, actions::pickCategory, actions::newCategory))
            TYPE_ROW -> RowHolder(LayoutInflater.from(context).inflate(R.layout.view_campo_drawer_row, parent, false))
            else -> TextHolder(LayoutInflater.from(context).inflate(textLayout(viewType), parent, false) as TextView)
        }
    }

    private fun textLayout(viewType: Int): Int = when (viewType) {
        TYPE_LETTER -> R.layout.view_campo_drawer_letter
        TYPE_LEGEND -> R.layout.view_campo_drawer_legend
        else -> R.layout.view_campo_drawer_label
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = getItem(position)) {
            is DrawerRow.Label -> (holder as TextHolder).view.text = labelOf(holder.view, row)
            is DrawerRow.Categories -> (holder as CategoriesHolder).fields.bind(row)
            is DrawerRow.Letter -> (holder as TextHolder).view.text = row.letter
            DrawerRow.Legend -> (holder as TextHolder).view.text = holder.view.context.getString(
                R.string.k4cher_drawer_legend, AppFormat.number(holder.view.context, GatePolicy.HALF_SECONDS)
            )
            is DrawerRow.App -> (holder as RowHolder).bindApp(row)
            is DrawerRow.Found -> (holder as RowHolder).bindFound(row.result)
            is DrawerRow.Contact -> (holder as RowHolder).bindContact(row.result)
            is DrawerRow.Web -> (holder as RowHolder).bindWeb(row.query)
            is DrawerRow.Choose -> (holder as RowHolder).bindChoose(row.id)
        }
    }

    private fun labelOf(view: View, row: DrawerRow.Label): String {
        val context = view.context
        return when (row.section) {
            Section.CATEGORIES -> context.getString(R.string.k4cher_drawer_categories)
            Section.ALL -> context.getString(
                R.string.k4cher_drawer_all, row.name ?: context.getString(R.string.k4cher_drawer_all_name)
            )
            Section.APPS -> context.getString(R.string.k4cher_drawer_apps)
            Section.PLACES -> context.getString(R.string.k4cher_drawer_places)
            Section.TASKS -> context.getString(R.string.k4cher_drawer_tasks)
            Section.NOTES -> context.getString(R.string.k4cher_notes_title)
            Section.READINGS -> context.getString(R.string.k4cher_drawer_readings)
            Section.CONTACTS -> context.getString(R.string.k4cher_drawer_contacts)
        }
    }

    private class TextHolder(val view: TextView) : RecyclerView.ViewHolder(view)

    private class CategoriesHolder(val fields: CategoryFields) : RecyclerView.ViewHolder(fields.view) {
        init {
            fields.view.layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private inner class RowHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val icon: ImageView = view.findViewById(R.id.campoRowIcon)
        private val title: TextView = view.findViewById(R.id.campoRowTitle)
        private val detail: TextView = view.findViewById(R.id.campoRowDetail)

        private fun reset(text: CharSequence, word: String?, italic: Boolean = false) {
            title.text = text
            title.setTypeface(Typeface.SERIF, if (italic) Typeface.ITALIC else Typeface.NORMAL)
            detail.text = word
            detail.visibility = if (word == null) View.GONE else View.VISIBLE
            itemView.alpha = 1f
            itemView.contentDescription = null
            itemView.setOnLongClickListener(null)
            itemView.isLongClickable = false
        }

        fun bindApp(row: DrawerRow.App) {
            val app = row.app
            val level = Gate.shownLevel(itemView.context, app.packageName, levelOf(app.packageName))
            reset(app.label, if (row.inResults) levelWord(level) else null)
            itemView.contentDescription = Gate.spokenLabel(itemView.context, app.label, level)
            icon.visibility = View.VISIBLE
            icon.setImageDrawable(glyph(app))
            itemView.alpha = when (level) {
                CensorLevel.FREE -> 1f
                CensorLevel.HALF -> HALF_ALPHA
                CensorLevel.CENSORED -> CENSORED_ALPHA
            }
            itemView.setOnClickListener { actions.openApp(itemView, app) }
            itemView.setOnLongClickListener {
                actions.appMenu(icon, app)
                true
            }
        }

        private fun levelWord(level: CensorLevel): String {
            val context = itemView.context
            return when (level) {
                CensorLevel.FREE -> context.getString(R.string.k4cher_drawer_level_free)
                CensorLevel.HALF -> context.getString(
                    R.string.k4cher_drawer_level_half, AppFormat.number(context, GatePolicy.HALF_SECONDS)
                )
                CensorLevel.CENSORED -> context.getString(R.string.k4cher_drawer_level_censored)
            }
        }

        fun bindFound(result: SearchResult.Extra) {
            reset(result.title, describe(result), italic = true)
            icon.visibility = View.GONE
            itemView.setOnClickListener { actions.openFound(result) }
        }

        fun bindContact(result: SearchResult.Contact) {
            reset(result.name, null)
            icon.visibility = View.VISIBLE
            icon.setImageDrawable(result.photo)
            itemView.setOnClickListener { actions.openContact(result) }
        }

        fun bindWeb(query: String) {
            reset(itemView.context.getString(R.string.k4cher_drawer_web, query), WEB_MARK, italic = true)
            icon.visibility = View.GONE
            itemView.alpha = WEB_ALPHA
            itemView.setOnClickListener { actions.searchWeb(query) }
        }

        fun bindChoose(id: String) {
            reset(itemView.context.getString(R.string.k4cher_drawer_choose_apps), null, italic = true)
            icon.visibility = View.GONE
            itemView.alpha = WEB_ALPHA
            itemView.setOnClickListener { actions.chooseApps(id) }
        }
    }

    // A row stays the same view while the list changes around it: an app
    // by its key, anything else by what it shows.
    private object Same : DiffUtil.ItemCallback<DrawerRow>() {
        override fun areItemsTheSame(oldItem: DrawerRow, newItem: DrawerRow): Boolean =
            if (oldItem is DrawerRow.App && newItem is DrawerRow.App) {
                Gate.keyOf(oldItem.app) == Gate.keyOf(newItem.app)
            } else {
                oldItem == newItem || (oldItem is DrawerRow.Categories && newItem is DrawerRow.Categories)
            }

        override fun areContentsTheSame(oldItem: DrawerRow, newItem: DrawerRow): Boolean = oldItem == newItem
    }

    private companion object {
        const val TYPE_LABEL = 0
        const val TYPE_CATEGORIES = 1
        const val TYPE_LETTER = 2
        const val TYPE_ROW = 3
        const val TYPE_LEGEND = 4
        const val HALF_ALPHA = 0.7f
        const val CENSORED_ALPHA = 0.45f
        const val WEB_ALPHA = 0.75f
        const val WEB_MARK = "↗"
    }
}
