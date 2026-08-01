package com.mihaicrisan.busucluj.feature.search

/** Anything with a line number the search box can match against. */
interface MatchableRoute {
    val shortName: String
}

/**
 * Fuzzy, order-independent line matching shared by the Search and Schedules tabs —
 * typing "31M" finds "M31".
 */
object RouteMatching {
    /**
     * Routes whose short name contains every query character (any order), ranked by
     * relevance then natural order. Empty query → input unchanged.
     */
    fun <T : MatchableRoute> filter(routes: List<T>, query: String): List<T> {
        val q = query.uppercase().trim()
        if (q.isEmpty()) return routes
        return routes
            .filter { containsChars(q, it.shortName.uppercase()) }
            .sortedWith(
                compareBy<T> { relevance(it.shortName.uppercase(), q) }
                    .thenBy(NaturalOrder) { it.shortName },
            )
    }

    /**
     * True when every character of [query] (with multiplicity) appears in [name],
     * regardless of order — so "31M" matches "M31".
     */
    fun containsChars(query: String, name: String): Boolean {
        val counts = HashMap<Char, Int>()
        for (c in name) counts[c] = (counts[c] ?: 0) + 1
        for (c in query) {
            val remaining = counts[c] ?: 0
            if (remaining == 0) return false
            counts[c] = remaining - 1
        }
        return true
    }

    /** Lower is better: exact, then prefix, then same-length (anagram), then else. */
    fun relevance(name: String, query: String): Int = when {
        name == query -> 0
        name.startsWith(query) -> 1
        name.length == query.length -> 2
        else -> 3
    }
}

/** Case-insensitive and digit-run aware, so "9" sorts before "10". */
private object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (a[i].isDigit() && b[j].isDigit()) {
                val runA = i
                val runB = j
                while (i < a.length && a[i].isDigit()) i++
                while (j < b.length && b[j].isDigit()) j++
                val cmp = compareDigitRuns(a.substring(runA, i), b.substring(runB, j))
                if (cmp != 0) return cmp
            } else {
                val cmp = a[i].uppercaseChar().compareTo(b[j].uppercaseChar())
                if (cmp != 0) return cmp
                i++
                j++
            }
        }
        return (a.length - i).compareTo(b.length - j)
    }

    private fun compareDigitRuns(a: String, b: String): Int {
        val x = a.trimStart('0')
        val y = b.trimStart('0')
        if (x.length != y.length) return x.length - y.length
        val cmp = x.compareTo(y)
        return if (cmp != 0) cmp else a.length - b.length
    }
}
