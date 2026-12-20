package com.supernova.launcher.k4cher.campo.reading

// k4cher CAMPO lecturas: the posts kept after a fetch, and the ones the
// page lists. Pure, so it is tested off the device.
object Posts {

    // How often the page may fetch the feeds again on its own.
    const val REFRESH_MILLIS = 3L * 60 * 60 * 1000

    fun due(fetchedAt: Long, now: Long): Boolean = now - fetchedAt >= REFRESH_MILLIS || now < fetchedAt

    // [feedUrl]'s posts become the newest MAX_POSTS just fetched; a post
    // already kept keeps its read mark. Other feeds' posts stay as they are.
    fun merge(kept: List<Post>, feedUrl: String, fetched: List<FeedParser.Entry>): List<Post> {
        val readIds = kept.filter { it.feedUrl == feedUrl && it.read }.mapTo(HashSet()) { it.id }
        val fresh = fetched.sortedByDescending { it.publishedAt }.take(FeedParser.MAX_POSTS).map {
            Post(it.id, feedUrl, it.title, it.author, it.publishedAt, it.link, read = it.id in readIds)
        }
        return kept.filter { it.feedUrl != feedUrl } + fresh
    }

    // Unread posts of the feeds still followed, the newest first.
    fun unread(posts: List<Post>, feeds: List<Feed>): List<Post> {
        val followed = feeds.mapTo(HashSet()) { it.url }
        return posts.filter { !it.read && it.feedUrl in followed }.sortedByDescending { it.publishedAt }
    }

    fun markRead(posts: List<Post>, feedUrl: String, id: String): List<Post> =
        posts.map { if (it.feedUrl == feedUrl && it.id == id) it.copy(read = true) else it }
}
