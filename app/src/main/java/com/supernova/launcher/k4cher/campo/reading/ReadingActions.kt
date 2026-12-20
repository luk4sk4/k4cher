package com.supernova.launcher.k4cher.campo.reading

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.view.View
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDialogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

// k4cher CAMPO lecturas: adding, changing and removing what the page lists.
// Documents come through Android's own file picker (the Storage Access
// Framework), with a lasting read grant that "Quitar" gives back; a
// publication is followed by its name or its feed's address.
//
// Made while the launcher is created: it registers for the picker's result.
internal class ReadingActions(private val activity: FragmentActivity) {

    private val store = ReadingStore.get(activity)
    private val picker = activity.registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) activity.lifecycleScope.launch { onPicked(uris) }
    }

    fun addDocuments() {
        runCatching { picker.launch(Library.MIMES) }
    }

    private suspend fun onPicked(uris: List<Uri>) {
        val known = store.read().items.mapTo(HashSet()) { it.uri }
        val drafts = withContext(Dispatchers.IO) {
            uris.filter { it.toString() !in known }.mapNotNull(::draft)
        }
        if (drafts.isEmpty()) return
        val kinds = listOf(ReadingKind.BOOK, ReadingKind.PAPER)
        var chosen = kinds.indexOf(Library.defaultKind(drafts.first().mime))
        CampoDialogs.builder(activity)
            .setTitle(R.string.k4cher_reading_kind_title)
            .setSingleChoiceItems(
                arrayOf(
                    activity.getString(R.string.k4cher_reading_book),
                    activity.getString(R.string.k4cher_reading_paper)
                ),
                chosen
            ) { _, which -> chosen = which }
            .setPositiveButton(R.string.k4cher_reading_add_confirm) { _, _ ->
                val kind = kinds[chosen]
                store.editItems { items ->
                    items + drafts.map { it.copy(kind = kind) }.filter { d -> items.none { it.uri == d.uri } }
                }
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> drafts.forEach { release(it.uri) } }
            .setOnCancelListener { drafts.forEach { release(it.uri) } }
            .show()
    }

    // The document as the library keeps it, its pages counted for a PDF;
    // null when no lasting grant could be taken.
    private fun draft(uri: Uri): ReadingItem? {
        val resolver = activity.contentResolver
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            return null
        }
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        val mime = resolver.getType(uri)?.takeIf { it in Library.MIMES }
            ?: if (name.orEmpty().endsWith(".epub", ignoreCase = true)) Library.EPUB else Library.PDF
        val pages = if (mime == Library.PDF) countPages(uri) else 0
        return ReadingItem(
            id = UUID.randomUUID().toString(),
            uri = uri.toString(),
            title = Library.titleFrom(name).ifEmpty { activity.getString(R.string.k4cher_reading_untitled) },
            kind = Library.defaultKind(mime),
            mime = mime,
            pageCount = pages,
            addedAt = System.currentTimeMillis()
        )
    }

    private fun countPages(uri: Uri): Int = runCatching {
        activity.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
            android.graphics.pdf.PdfRenderer(fd).use { it.pageCount }
        } ?: 0
    }.getOrDefault(0)

    private fun release(uri: String) {
        runCatching {
            activity.contentResolver.releasePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    // A long press on a document: open, rename, book or paper, finished or not, remove.
    fun itemMenu(anchor: View, item: ReadingItem) {
        PopupMenu(activity, anchor).apply {
            menu.add(R.string.k4cher_reading_open).setOnMenuItemClickListener {
                ReadingOpener.open(activity, item)
                true
            }
            menu.add(R.string.k4cher_reading_rename).setOnMenuItemClickListener { rename(item); true }
            val other = if (item.kind == ReadingKind.BOOK) ReadingKind.PAPER else ReadingKind.BOOK
            val kindRow =
                if (other == ReadingKind.BOOK) R.string.k4cher_reading_make_book else R.string.k4cher_reading_make_paper
            menu.add(kindRow).setOnMenuItemClickListener {
                store.editItem(item.id) { it.copy(kind = other) }
                true
            }
            val doneRow =
                if (item.finished) R.string.k4cher_reading_mark_unfinished else R.string.k4cher_reading_mark_finished
            menu.add(doneRow).setOnMenuItemClickListener {
                store.editItem(item.id) { it.copy(finished = !item.finished) }
                true
            }
            menu.add(R.string.k4cher_reading_remove).setOnMenuItemClickListener {
                store.editItems { items -> items.filterNot { it.id == item.id } }
                release(item.uri)
                true
            }
            show()
        }
    }

    private fun rename(item: ReadingItem) {
        val field = ReadingViews.field(activity, item.title, null)
        CampoDialogs.builder(activity)
            .setTitle(R.string.k4cher_reading_rename)
            .setView(ReadingViews.framed(field))
            .setPositiveButton(R.string.k4cher_reading_save) { _, _ ->
                val title = field.text.toString().trim()
                if (title.isNotEmpty()) store.editItem(item.id) { it.copy(title = title) }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // "+ publicación": a name or an address, read at once so a wrong one says so.
    fun followFeed() {
        val hint = activity.getString(R.string.k4cher_reading_feed_hint)
        val field = ReadingViews.field(activity, "", hint, address = true)
        CampoDialogs.builder(activity)
            .setTitle(R.string.k4cher_reading_feed_title)
            .setView(ReadingViews.framed(field))
            .setPositiveButton(R.string.k4cher_reading_feed_follow) { _, _ -> follow(field.text.toString()) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun follow(typed: String) {
        val url = FeedUrl.normalise(typed)
        if (url == null) {
            Toast.makeText(activity, R.string.k4cher_reading_feed_invalid, Toast.LENGTH_SHORT).show()
            return
        }
        activity.lifecycleScope.launch {
            if (store.read().feeds.any { it.url == url }) {
                Toast.makeText(activity, R.string.k4cher_reading_feed_exists, Toast.LENGTH_SHORT).show()
                return@launch
            }
            store.editFeeds { it + Feed(url) }
            if (FeedSync.fetchOne(activity, url) == null) {
                store.editFeeds { feeds -> feeds.filterNot { it.url == url } }
                Toast.makeText(activity, R.string.k4cher_reading_feed_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    // A long press on a post: mark it read, or stop following its publication.
    fun postMenu(anchor: View, post: Post, feed: Feed?) {
        PopupMenu(activity, anchor).apply {
            menu.add(R.string.k4cher_reading_post_read).setOnMenuItemClickListener {
                store.editPosts { Posts.markRead(it, post.feedUrl, post.id) }
                true
            }
            val name = feed?.title?.ifEmpty { null } ?: post.feedUrl.toUri().host.orEmpty()
            menu.add(activity.getString(R.string.k4cher_reading_unfollow, name)).setOnMenuItemClickListener {
                store.editFeeds { feeds -> feeds.filterNot { it.url == post.feedUrl } }
                store.editPosts { posts -> posts.filterNot { it.feedUrl == post.feedUrl } }
                true
            }
            show()
        }
    }
}
