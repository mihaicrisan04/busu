package com.mihaicrisan.busucluj.feature.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private data class Route(override val shortName: String) : MatchableRoute

class RouteMatchingTests {
    private fun names(routes: List<String>, query: String) =
        RouteMatching.filter(routes.map(::Route), query).map { it.shortName }

    @Test
    fun matchesAnagramOfLineNumber() {
        assertEquals(listOf("M31"), names(listOf("M31", "24", "5"), "31M"))
    }

    @Test
    fun queryIsCaseInsensitiveAndTrimmed() {
        assertEquals(listOf("M31"), names(listOf("M31", "24"), "  31m  "))
    }

    @Test
    fun emptyQueryReturnsInputUnchanged() {
        val routes = listOf("25", "9", "M31")
        assertEquals(routes, names(routes, ""))
        assertEquals(routes, names(routes, "   "))
    }

    @Test
    fun charactersCountWithMultiplicity() {
        assertTrue(RouteMatching.containsChars("11", "M11"))
        assertFalse(RouteMatching.containsChars("11", "M1"))
        assertFalse(RouteMatching.containsChars("311", "M31"))
        assertTrue(RouteMatching.containsChars("", "M31"))
    }

    @Test
    fun relevanceRanksExactThenPrefixThenAnagram() {
        assertEquals(0, RouteMatching.relevance("M31", "M31"))
        assertEquals(1, RouteMatching.relevance("M31B", "M31"))
        assertEquals(2, RouteMatching.relevance("31M", "M31"))
        assertEquals(3, RouteMatching.relevance("M310", "31"))
    }

    @Test
    fun resultsAreRankedByRelevance() {
        assertEquals(
            listOf("5", "25", "35"),
            names(listOf("35", "25", "5"), "5"),
        )
    }

    @Test
    fun tiesFallBackToNaturalOrder() {
        assertEquals(
            listOf("10", "100", "101"),
            names(listOf("101", "100", "10"), "0"),
        )
    }

    @Test
    fun numbersSortNumericallyNotLexicographically() {
        assertEquals(
            listOf("M2", "M9", "M10", "M24"),
            names(listOf("M24", "M10", "M9", "M2"), "M"),
        )
    }

    @Test
    fun nonMatchingRoutesAreDropped() {
        assertEquals(emptyList<String>(), names(listOf("24", "25"), "7"))
    }

    @Test
    fun queryLongerThanNameNeverMatches() {
        assertEquals(emptyList<String>(), names(listOf("M31"), "M310"))
    }
}
