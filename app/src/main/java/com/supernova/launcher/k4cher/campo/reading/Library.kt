package com.supernova.launcher.k4cher.campo.reading

// k4cher CAMPO lecturas: the rules of the library, pure so they are tested
// off the device. What "sigues en" points at, which papers wait in the
// queue, and how far along a document is.
object Library {

    const val PDF = "application/pdf"
    const val EPUB = "application/epub+zip"
    val MIMES = arrayOf(PDF, EPUB)

    // How many papers the page lists before it stops.
    const val QUEUE_MAX = 4

    // A PDF is a paper unless the user says otherwise; an EPUB is a book.
    fun defaultKind(mime: String): ReadingKind = if (mime == EPUB) ReadingKind.BOOK else ReadingKind.PAPER

    // "Ficciones.epub" reads as "Ficciones"; a name with no extension stays.
    fun titleFrom(displayName: String?): String {
        val name = displayName?.trim().orEmpty()
        val dot = name.lastIndexOf('.')
        val bare = if (dot > 0 && name.length - dot <= MAX_EXTENSION) name.substring(0, dot) else name
        return bare.replace('_', ' ').trim()
    }

    // 0..1 for a PDF whose pages are known, the pages before the one open
    // counted as read; null when the progress can't be told (an EPUB read
    // elsewhere). A finished document is whole.
    fun progress(item: ReadingItem): Float? = when {
        item.finished -> 1f
        item.pageCount <= 0 -> null
        else -> (item.page.toFloat() / item.pageCount).coerceIn(0f, 1f)
    }

    // The whole number of percent, rounded down, or null when unknown.
    fun percent(item: ReadingItem): Int? = progress(item)?.let { (it * HUNDRED).toInt() }

    fun isUnfinished(item: ReadingItem): Boolean = !item.finished

    // The one "sigues en" points at: the unfinished document opened last,
    // or, before any is opened, the one added last.
    fun current(items: List<ReadingItem>): ReadingItem? =
        items.filter(::isUnfinished).maxByOrNull { it.lastOpened ?: it.addedAt }

    // Unfinished papers other than the current one, the newest first.
    fun queue(items: List<ReadingItem>, current: ReadingItem?): List<ReadingItem> =
        shelf(items, current, ReadingKind.PAPER)

    // Unfinished books other than the current one, the newest first.
    fun books(items: List<ReadingItem>, current: ReadingItem?): List<ReadingItem> =
        shelf(items, current, ReadingKind.BOOK)

    private fun shelf(items: List<ReadingItem>, current: ReadingItem?, kind: ReadingKind) =
        items.filter { it.kind == kind && isUnfinished(it) && it.id != current?.id }
            .sortedByDescending { it.lastOpened ?: it.addedAt }
            .take(QUEUE_MAX)

    // A page reached in the reader: the last one finishes the document,
    // unless it is also the first (a one-page PDF is not done by opening it).
    fun withPage(item: ReadingItem, page: Int, pageCount: Int): ReadingItem {
        val count = pageCount.coerceAtLeast(0)
        val at = if (count == 0) 0 else page.coerceIn(0, count - 1)
        return item.copy(page = at, pageCount = count, finished = item.finished || (count > 1 && at == count - 1))
    }

    private const val MAX_EXTENSION = 6
    private const val HUNDRED = 100
}
