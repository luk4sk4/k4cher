package com.supernova.launcher.k4cher.campo.reading

import android.content.Context
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

// k4cher CAMPO lecturas: the only network k4cher uses. It fetches the feeds
// the user follows, over HTTPS only, when the reading page is shown (at
// most every three hours) or when asked to; never in the background. No
// cookies, no caches, nothing sent but the request itself.
object FeedSync {

    private const val CONNECT_MS = 10_000
    private const val READ_MS = 15_000
    private const val MAX_BYTES = 8 * 1024 * 1024
    private const val BUFFER = 16 * 1024
    private const val RELAXED = "http://xmlpull.org/v1/doc/features.html#relaxed"
    private const val ACCEPT = "application/rss+xml, application/atom+xml, application/xml, text/xml"
    private const val OK_FIRST = 200
    private const val OK_LAST = 299

    private val running = Mutex()

    // Fetches every feed when due (or [force]d); true when any was read.
    suspend fun refresh(context: Context, force: Boolean): Boolean = running.withLock {
        val store = ReadingStore.get(context)
        val now = System.currentTimeMillis()
        val state = store.read()
        if (state.feeds.isEmpty() || (!force && !Posts.due(state.fetchedAt, now))) return@withLock false
        var any = false
        state.feeds.forEach { feed ->
            val parsed = withContext(Dispatchers.IO) { runCatching { fetch(feed.url) }.getOrNull() }
            if (parsed != null) {
                any = true
                save(context, store, feed, parsed, now)
            }
        }
        PostBodies.prune(context, store.read().posts)
        any
    }

    // A feed just added: read it at once, so the page shows its posts.
    suspend fun fetchOne(context: Context, url: String): FeedParser.Parsed? = running.withLock {
        val parsed = withContext(Dispatchers.IO) { runCatching { fetch(url) }.getOrNull() } ?: return@withLock null
        save(context, ReadingStore.get(context), Feed(url, parsed.title), parsed, null)
        parsed
    }

    private suspend fun save(context: Context, store: ReadingStore, feed: Feed, parsed: FeedParser.Parsed, at: Long?) {
        withContext(Dispatchers.IO) {
            parsed.posts.forEach { PostBodies.write(context, feed.url, it.id, it.html) }
        }
        if (parsed.title.isNotEmpty() && parsed.title != feed.title) {
            store.editFeeds { feeds -> feeds.map { if (it.url == feed.url) it.copy(title = parsed.title) else it } }
        }
        store.savePosts({ Posts.merge(it, feed.url, parsed.posts) }, at ?: store.read().fetchedAt)
    }

    @Throws(IOException::class)
    private fun fetch(url: String): FeedParser.Parsed {
        val connection = URL(url).openConnection() as? HttpsURLConnection ?: throw IOException("https only")
        try {
            connection.connectTimeout = CONNECT_MS
            connection.readTimeout = READ_MS
            connection.useCaches = false
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "k4cher")
            connection.setRequestProperty("Accept", ACCEPT)
            // A redirect never leaves https (HttpURLConnection doesn't follow
            // across protocols), but it is checked all the same.
            val code = connection.responseCode
            if (code !in OK_FIRST..OK_LAST || connection.url.protocol != "https") throw IOException("HTTP $code")
            val bytes = connection.inputStream.use(::readCapped)
            return FeedParser.parse(PullFeedXml(parser(bytes)))
        } finally {
            connection.disconnect()
        }
    }

    private fun readCapped(input: java.io.InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_BYTES) throw IOException("feed too large")
        }
        return out.toByteArray()
    }

    private fun parser(bytes: ByteArray): XmlPullParser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        // HTML entities (&nbsp;) outside CDATA would stop a strict parser.
        runCatching { setFeature(RELAXED, true) }
        setInput(ByteArrayInputStream(bytes), null)
    }

    // Android's pull parser seen through FeedXml.
    private class PullFeedXml(private val parser: XmlPullParser) : FeedXml {
        override fun next(): Int {
            var mapped: Int? = null
            while (mapped == null) {
                mapped = when (parser.next()) {
                    XmlPullParser.START_TAG -> FeedXml.START
                    XmlPullParser.END_TAG -> FeedXml.END
                    XmlPullParser.TEXT -> FeedXml.TEXT
                    XmlPullParser.END_DOCUMENT -> FeedXml.DONE
                    else -> null
                }
            }
            return mapped
        }

        override val name: String get() = parser.name.orEmpty()
        override val text: String get() = parser.text.orEmpty()
        override fun attribute(name: String): String? = parser.getAttributeValue(null, name)
    }
}
