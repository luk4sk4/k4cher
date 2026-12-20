package com.supernova.launcher.k4cher

// k4cher: how much friction an app gets before it opens.
//
// CENSORED is the default for every app: the wait doubles with each open
// of that app today (ScreenZen's escalating delay). HALF is for tools you
// use on purpose but drift into (a browser, search): the same short wait
// every time. FREE opens straight away, and is what the gate offers instead
// while you wait.
enum class CensorLevel { FREE, HALF, CENSORED }

object GatePolicy {

    const val HALF_SECONDS = 3
    const val CENSORED_BASE_SECONDS = 5
    const val CENSORED_MAX_SECONDS = 60

    // The wait before "Open anyway" turns on; 0 means no gate at all.
    fun waitSeconds(level: CensorLevel, opensToday: Int): Int = when (level) {
        CensorLevel.FREE -> 0
        CensorLevel.HALF -> HALF_SECONDS
        CensorLevel.CENSORED -> {
            // 5, 10, 20, 40, 60, 60... The shift is capped so it never overflows.
            val doubled = CENSORED_BASE_SECONDS.toLong() shl opensToday.coerceIn(0, MAX_SHIFT)
            doubled.coerceAtMost(CENSORED_MAX_SECONDS.toLong()).toInt()
        }
    }

    // Only apps set away from the default are stored. The launcher itself is
    // never gated: its own Settings entry sits in the drawer.
    fun levelOf(packageName: String, levels: Map<String, CensorLevel>, ownPackage: String): CensorLevel =
        if (packageName == ownPackage) CensorLevel.FREE else levels[packageName] ?: CensorLevel.CENSORED

    // Stored as "package=LEVEL" strings; anything unreadable is dropped and
    // so falls back to CENSORED, the safe side.
    fun encodeLevels(levels: Map<String, CensorLevel>): Set<String> =
        levels.filterValues { it != CensorLevel.CENSORED }
            .mapTo(mutableSetOf()) { (pkg, level) -> "$pkg=${level.name}" }

    fun decodeLevels(raw: Set<String>?): Map<String, CensorLevel> =
        raw.orEmpty().mapNotNull { entry ->
            val pkg = entry.substringBefore('=', "")
            val level = CensorLevel.entries.firstOrNull { it.name == entry.substringAfter('=', "") }
            if (pkg.isEmpty() || level == null) null else pkg to level
        }.toMap()

    // Opens counted per app for one day ("2026-12-20"); a new day starts at 0.
    data class Opens(val day: String, val counts: Map<String, Int>) {
        fun today(day: String): Opens = if (day == this.day) this else Opens(day, emptyMap())
        fun of(packageName: String): Int = counts[packageName] ?: 0
        fun plus(packageName: String): Opens = copy(counts = counts + (packageName to of(packageName) + 1))
    }

    fun encodeOpens(opens: Opens): Set<String> = opens.counts.mapTo(mutableSetOf()) { (pkg, n) -> "$pkg=$n" }

    fun decodeOpens(day: String?, raw: Set<String>?): Opens = Opens(
        day.orEmpty(),
        raw.orEmpty().mapNotNull { entry ->
            val n = entry.substringAfterLast('=', "").toIntOrNull()
            val pkg = entry.substringBeforeLast('=', "")
            if (pkg.isEmpty() || n == null) null else pkg to n
        }.toMap()
    )

    private const val MAX_SHIFT = 8
}
