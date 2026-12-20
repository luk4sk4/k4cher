package com.supernova.launcher.k4cher.campo.reading

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import com.supernova.launcher.R

// k4cher CAMPO lecturas: opening what the page, the home line and the gate
// point at. PDFs, posts and poems open in k4cher's own calm readers, in
// their own task so home and recents treat them as an app of their own;
// an EPUB goes to the reading app the user has, with a read grant.
object ReadingOpener {

    fun open(context: Context, item: ReadingItem) {
        ReadingStore.get(context).editItem(item.id) { it.copy(lastOpened = System.currentTimeMillis()) }
        if (item.isPdf) {
            start(context, Intent(context, ReaderActivity::class.java).putExtra(ReaderActivity.EXTRA_ID, item.id))
            return
        }
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(item.uri.toUri(), item.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(view)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.k4cher_reading_no_app, Toast.LENGTH_LONG).show()
        }
    }

    fun openPost(context: Context, post: Post) = start(
        context,
        Intent(context, ArticleActivity::class.java)
            .putExtra(ArticleActivity.EXTRA_FEED, post.feedUrl)
            .putExtra(ArticleActivity.EXTRA_ID, post.id)
    )

    fun openPoem(context: Context) = start(context, Intent(context, PoemActivity::class.java))

    // The reading task holds one reader at a time: opening another replaces
    // it (its place is already saved on pause), so Back always lands home
    // instead of on whatever was read before.
    private fun start(context: Context, intent: Intent) {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }
}
