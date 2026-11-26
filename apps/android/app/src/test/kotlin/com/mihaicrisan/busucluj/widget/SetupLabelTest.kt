package com.mihaicrisan.busucluj.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What a locked board says it was set up for. */
class SetupLabelTest {
    private val lines = BoardSource.samples(listOf(2, 2, 2, 2))

    @Test
    fun oneLineShowsItsTerminals() {
        assertEquals("25 · Clăbucet · Snagov Nord", lines.take(1).setupLabel())
        assertEquals("25 · Clăbucet", BoardSource.samples(listOf(1)).setupLabel())
    }

    @Test
    fun severalLinesShowTheirNumbers() {
        assertEquals("25 · 35", lines.take(2).setupLabel())
        assertEquals("25 · 35 · 24B · 9", lines.setupLabel())
    }

    @Test
    fun nothingSetUpSaysNothing() {
        assertNull(emptyList<BoardSource>().setupLabel())
    }
}
