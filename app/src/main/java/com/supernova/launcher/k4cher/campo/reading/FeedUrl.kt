package com.supernova.launcher.k4cher.campo.reading

// k4cher CAMPO lecturas: what the user types to follow a publication,
// turned into the https address of its feed. Pure, so it is tested off the
// device.
//
//   nombre                          -> https://nombre.substack.com/feed
//   @nombre, substack.com/@nombre   -> https://nombre.substack.com/feed
//   nombre.substack.com(/p/…)       -> https://nombre.substack.com/feed
//   www.blog.org                    -> https://www.blog.org/feed (a Substack on its own domain)
//   https://blog.org/rss.xml        -> kept as it is
//   http://…                        -> the same address over https: k4cher never fetches plain http
object FeedUrl {

    private val NAME = Regex("[a-z0-9][a-z0-9-]{0,62}")
    private val HOST = Regex("[a-z0-9-]+(\\.[a-z0-9-]+)+")
    private const val SUBSTACK = "substack.com"
    private const val FEED = "/feed"
    private const val HTTPS = "https://"
    private const val HTTP = "http://"

    // Null when [input] can't be a publication or a feed address.
    fun normalise(input: String): String? {
        val typed = input.trim()
        if (typed.isEmpty() || typed.any(Char::isWhitespace)) return null
        val lower = typed.lowercase()
        val rest = when {
            lower.startsWith(HTTPS) -> typed.substring(HTTPS.length)
            lower.startsWith(HTTP) -> typed.substring(HTTP.length)
            else -> typed
        }
        val host = rest.substringBefore('/')
        return address(host.lowercase(), rest.substring(host.length).trimEnd('/'))
    }

    private fun address(host: String, path: String): String? =
        when {
            host.startsWith("@") || '.' !in host -> publication(host.removePrefix("@"))
            !HOST.matches(host) -> null
            host == SUBSTACK || host == "www.$SUBSTACK" -> publication(path.removePrefix("/@").substringBefore('/'))
            host.endsWith(".$SUBSTACK") -> HTTPS + host + FEED
            path.isEmpty() -> HTTPS + host + FEED
            else -> HTTPS + host + path
        }

    private fun publication(name: String): String? {
        val lower = name.lowercase()
        return if (NAME.matches(lower)) "$HTTPS$lower.$SUBSTACK$FEED" else null
    }
}
