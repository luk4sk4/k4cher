package com.supernova.launcher.k4cher.guard

// k4cher: GuardState in and out of string sets, the way FocusStore keeps
// its levels. Anything unreadable is dropped, which is always the lenient
// side for a time (no session, no rest) and never locks anything.
object GuardCodec {

    // "key=123"; the key may itself hold "=" (it's split at the last one).
    fun encodeTimes(times: Map<String, Long>): Set<String> = times.mapTo(mutableSetOf()) { (k, v) -> "$k=$v" }

    fun decodeTimes(raw: Set<String>?): Map<String, Long> = raw.orEmpty().mapNotNull { entry ->
        val key = entry.substringBeforeLast('=', "")
        val value = entry.substringAfterLast('=', "").toLongOrNull()
        if (key.isEmpty() || value == null) null else key to value
    }.toMap()

    // "package=what was written": split at the first "=", a package has none.
    fun encodeTexts(texts: Map<String, String>): Set<String> = texts.mapTo(mutableSetOf()) { (k, v) -> "$k=$v" }

    fun decodeTexts(raw: Set<String>?): Map<String, String> =
        raw.orEmpty().filter { it.indexOf('=') > 0 }.associate { it.substringBefore('=') to it.substringAfter('=') }

    // A focus as "until" plus its maleta; no focus when the time is missing.
    fun decodeFocus(untilMs: Long?, maleta: Set<String>?): Focus? =
        untilMs?.takeIf { it > 0 }?.let { Focus(it, maleta.orEmpty()) }

    fun encodeSchedules(schedules: List<Schedule>): String = schedules.joinToString("\n", transform = Schedule::encode)

    fun decodeSchedules(raw: String?): List<Schedule> =
        raw.orEmpty().lines().filter { it.isNotBlank() }.mapNotNull(Schedule::decode).distinctBy { it.id }
}
