package com.supernova.launcher.k4cher.campo.reading

import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isEmpty
import androidx.core.view.isNotEmpty
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.FieldDrawable
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

// k4cher CAMPO: lecturas, right of INICIO (campo-pila.html, row 1). On the
// reading field, what you are reading now and how far along; the newest
// unread posts of the publications you follow; the papers waiting. Below,
// on its own field, the poem of the day, whole. Feeds are fetched as the
// page comes into view, at most every three hours, or when asked.
internal class ReadingsPage(private val activity: FragmentActivity, val view: View) {

    private val store = ReadingStore.get(activity)
    private val actions = ReadingActions(activity)
    private val current: View = view.findViewById(R.id.readingCurrent)
    private val empty: View = view.findViewById(R.id.readingEmpty)
    private val postsLabel: TextView = view.findViewById(R.id.readingPostsLabel)
    private val posts: LinearLayout = view.findViewById(R.id.readingPosts)
    private val postsEmpty: TextView = view.findViewById(R.id.readingPostsEmpty)
    private val refresh: TextView = view.findViewById(R.id.readingRefresh)
    private val queue: LinearLayout = view.findViewById(R.id.readingQueue)
    private val books: LinearLayout = view.findViewById(R.id.readingBooks)
    private var refreshing = false

    init {
        FieldDrawable.paint(view.findViewById(R.id.campoReadingsField), R.color.campo_page_readings)
        FieldDrawable.paint(view.findViewById(R.id.readingPoemField), R.color.campo_poem_field)
        view.findViewById<View>(R.id.readingEmptyAdd).setOnClickListener { actions.addDocuments() }
        view.findViewById<View>(R.id.readingAdd).setOnClickListener { actions.addDocuments() }
        view.findViewById<View>(R.id.readingAddFeed).setOnClickListener { actions.followFeed() }
        view.findViewById<View>(R.id.readingPoemField).setOnClickListener { ReadingOpener.openPoem(activity) }
        refresh.setOnClickListener { refresh(force = true) }
        renderPoem()
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                store.snapshot.filterNotNull().collect(::render)
            }
        }
    }

    // The pager brought the page into view: a new day's poem, and the
    // feeds when they are due.
    fun onShown() {
        renderPoem()
        refresh(force = false)
    }

    private fun refresh(force: Boolean) {
        if (refreshing) return
        refreshing = true
        refresh.setText(R.string.k4cher_reading_refreshing)
        activity.lifecycleScope.launch {
            val read = FeedSync.refresh(activity, force)
            refreshing = false
            refresh.setText(R.string.k4cher_reading_refresh)
            if (force && !read) {
                Toast.makeText(activity, R.string.k4cher_reading_refresh_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun render(state: ReadingStore.Snapshot) {
        val now = Library.current(state.items)
        val nothing = state.items.none(Library::isUnfinished)
        empty.isVisible = nothing
        // The empty field's own "+ añadir" is the one to use until then.
        view.findViewById<View>(R.id.readingAdd).isVisible = !nothing
        renderCurrent(now)
        renderPosts(state)
        fill(queue, Library.queue(state.items, now))
        view.findViewById<View>(R.id.readingQueueEmpty).isVisible = queue.isEmpty() && now != null
        fill(books, Library.books(state.items, now))
        view.findViewById<View>(R.id.readingBooksLabel).isVisible = books.isNotEmpty()
    }

    private fun renderCurrent(item: ReadingItem?) {
        current.visibility = if (item == null) View.GONE else View.VISIBLE
        if (item == null) return
        current.findViewById<TextView>(R.id.readingCurrentTitle).text = item.title
        current.findViewById<TextView>(R.id.readingCurrentMeta).text =
            listOfNotNull(ReadingViews.meta(activity, item), ReadingViews.percent(activity, item)).joinToString(" · ")
        ReadingViews.progress(current.findViewById(R.id.readingCurrentProgress), Library.progress(item))
        current.setOnClickListener { ReadingOpener.open(activity, item) }
        current.setOnLongClickListener {
            actions.itemMenu(it, item)
            true
        }
    }

    private fun renderPosts(state: ReadingStore.Snapshot) {
        val unread = Posts.unread(state.posts, state.feeds)
        postsLabel.text = if (state.feeds.isEmpty()) {
            activity.getString(R.string.k4cher_reading_substack_label)
        } else {
            activity.getString(R.string.k4cher_reading_substack, AppFormat.number(activity, unread.size))
        }
        refresh.visibility = if (state.feeds.isEmpty()) View.GONE else View.VISIBLE
        posts.removeAllViews()
        unread.take(POSTS_SHOWN).forEachIndexed { i, post ->
            val feed = state.feeds.firstOrNull { it.url == post.feedUrl }
            posts.addView(
                ReadingViews.row(activity, post.title, dim = i > 0, { ReadingOpener.openPost(activity, post) }) {
                    actions.postMenu(it, post, feed)
                }
            )
        }
        postsEmpty.visibility = if (unread.isEmpty()) View.VISIBLE else View.GONE
        postsEmpty.setText(
            if (state.feeds.isEmpty()) R.string.k4cher_reading_substack_none else R.string.k4cher_reading_substack_done
        )
    }

    private fun fill(list: LinearLayout, items: List<ReadingItem>) {
        list.removeAllViews()
        items.forEachIndexed { i, item ->
            list.addView(
                ReadingViews.row(activity, ReadingViews.shelfLine(activity, item), dim = i > 0, {
                    ReadingOpener.open(activity, item)
                }) { actions.itemMenu(it, item) }
            )
        }
    }

    private fun renderPoem() {
        val poem = Poems.ofDay(activity) ?: return
        view.findViewById<TextView>(R.id.readingPoemLabel).text =
            activity.getString(R.string.k4cher_reading_poem, poem.title)
        view.findViewById<TextView>(R.id.readingPoemText).text = poem.text
        view.findViewById<TextView>(R.id.readingPoemAuthor).text = poem.author
    }

    private companion object {
        const val POSTS_SHOWN = 3
    }
}
