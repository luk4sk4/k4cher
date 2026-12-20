package com.supernova.launcher.k4cher.campo.reading

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.view.View
import androidx.activity.ComponentActivity
import androidx.core.net.toUri
import androidx.core.text.HtmlCompat
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ActivityK4cherArticleBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// k4cher CAMPO lecturas: a post read inside k4cher, without the site
// around it. The body kept at the last fetch (PostBodies), its images left
// out and its links live; opening it marks it read, and the time spent here
// counts as reading (ReadingClock). Nothing here touches the network.
class ArticleActivity : ComponentActivity() {

    private lateinit var binding: ActivityK4cherArticleBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(R.color.campo_bg)
        binding = ActivityK4cherArticleBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ReadingViews.insetScroll(binding.articleScroll)
        ReadingClock(this)
        binding.articleBody.movementMethod = LinkMovementMethod.getInstance()
        val feedUrl = intent.getStringExtra(EXTRA_FEED).orEmpty()
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()
        val store = ReadingStore.get(this)
        store.editPosts { Posts.markRead(it, feedUrl, id) }
        lifecycleScope.launch {
            val state = store.read()
            val post = state.posts.firstOrNull { it.feedUrl == feedUrl && it.id == id }
            if (post == null) {
                finish()
                return@launch
            }
            binding.articleFeed.text = state.feeds.firstOrNull { it.url == feedUrl }?.title.orEmpty()
            binding.articleTitle.text = post.title
            binding.articleMeta.text = listOfNotNull(
                post.author.takeIf { it.isNotBlank() },
                post.publishedAt.takeIf { it > 0 }?.let { AppFormat.date(this@ArticleActivity, it, DATE) }
            ).joinToString(" · ")
            binding.articleBody.text = withContext(Dispatchers.Default) {
                val html = PostBodies.read(this@ArticleActivity, feedUrl, id)
                HtmlCompat.fromHtml(withoutMedia(html), HtmlCompat.FROM_HTML_MODE_LEGACY).trimEnd()
            }
            showWebLink(post.link)
        }
    }

    private fun showWebLink(link: String) {
        if (!link.startsWith("https://") && !link.startsWith("http://")) return
        binding.articleWeb.visibility = View.VISIBLE
        binding.articleWeb.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, link.toUri()))
            } catch (_: ActivityNotFoundException) {
                binding.articleWeb.visibility = View.GONE
            }
        }
    }

    companion object {
        const val EXTRA_FEED = "k4cher.reading.feed"
        const val EXTRA_ID = "k4cher.reading.post"
        private const val DATE = "dMMMy"

        // Images, embeds, scripts and styles never show: text only.
        private val BLOCKS =
            Regex("<(script|style|svg|iframe|figure|video|audio)\\b[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE)
        private val TAGS = Regex("<(img|source|picture|button)\\b[^>]*>", RegexOption.IGNORE_CASE)

        internal fun withoutMedia(html: String): String = html.replace(BLOCKS, "").replace(TAGS, "")
    }
}
