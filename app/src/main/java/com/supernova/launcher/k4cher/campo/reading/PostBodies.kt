package com.supernova.launcher.k4cher.campo.reading

import android.content.Context
import java.io.File
import java.security.MessageDigest

// k4cher CAMPO lecturas: each post's body, one file per post in k4cher's
// own files, so the store itself stays small. Files of posts no longer kept
// are swept after each fetch.
object PostBodies {

    private const val DIR = "k4cher_posts"
    private const val BYTE = 0xFF
    private const val NINTH_BIT = 0x100

    private fun dir(context: Context) = File(context.filesDir, DIR)

    private fun file(context: Context, feedUrl: String, id: String) = File(dir(context), name(feedUrl, id))

    private fun name(feedUrl: String, id: String): String =
        MessageDigest.getInstance("SHA-256").digest("$feedUrl\n$id".toByteArray())
            .joinToString("") { Integer.toHexString((it.toInt() and BYTE) or NINTH_BIT).substring(1) } + ".html"

    fun write(context: Context, feedUrl: String, id: String, html: String) {
        dir(context).mkdirs()
        file(context, feedUrl, id).writeText(html)
    }

    // Empty when the body was never kept.
    fun read(context: Context, feedUrl: String, id: String): String =
        file(context, feedUrl, id).takeIf { it.isFile }?.readText().orEmpty()

    fun prune(context: Context, kept: List<Post>) {
        val names = kept.mapTo(HashSet()) { name(it.feedUrl, it.id) }
        dir(context).listFiles()?.filter { it.name !in names }?.forEach { it.delete() }
    }
}
