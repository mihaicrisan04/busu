package com.mihaicrisan.busucluj.feature.whatsnew

import com.mihaicrisan.busucluj.feature.map.sheet.TimetableAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsNewAutoplayTest {
    @Test
    fun aFillThatRunsOutTurnsToTheNextItem() {
        val autoplay = WhatsNewAutoplay(count = 4)
        assertTrue(autoplay.ranOut(0, held = false))
        assertEquals(1, autoplay.selection)
        assertFalse(autoplay.turnedByHand)
    }

    @Test
    fun theLastItemStays() {
        val autoplay = WhatsNewAutoplay(count = 4, start = 3)
        assertFalse(autoplay.ranOut(3, held = false))
        assertEquals(3, autoplay.selection)
    }

    @Test
    fun aRevisitNeverTurns() {
        val autoplay = WhatsNewAutoplay(count = 4)
        autoplay.ranOut(0, held = false)
        autoplay.select(0)
        assertTrue(autoplay.hasPlayed(0))
        assertFalse(autoplay.ranOut(0, held = false))
        assertFalse(autoplay.turnIfDue(held = false))
        assertEquals(0, autoplay.selection)
    }

    @Test
    fun anItemLeftHalfFilledCountsAsPlayed() {
        val autoplay = WhatsNewAutoplay(count = 4)
        autoplay.select(2)
        autoplay.select(0)
        assertFalse(autoplay.ranOut(0, held = false))
        assertEquals(0, autoplay.selection)
    }

    @Test
    fun aTappedActionKeepsThePage() {
        val autoplay = WhatsNewAutoplay(count = 4)
        autoplay.complete(0)
        assertFalse(autoplay.ranOut(0, held = false))
        assertEquals(0, autoplay.selection)
    }

    @Test
    fun aHoldTurnsThePageOnceItLetsGo() {
        val autoplay = WhatsNewAutoplay(count = 4)
        assertFalse(autoplay.ranOut(0, held = true))
        assertFalse(autoplay.turnIfDue(held = true))
        assertEquals(0, autoplay.selection)
        assertTrue(autoplay.turnIfDue(held = false))
        assertEquals(1, autoplay.selection)
        assertFalse(autoplay.turnIfDue(held = false))
    }

    @Test
    fun aStaleFillDoesntOverrideATab() {
        val autoplay = WhatsNewAutoplay(count = 4)
        autoplay.select(2)
        assertFalse(autoplay.ranOut(0, held = false))
        assertEquals(2, autoplay.selection)
    }

    @Test
    fun aTabTappedWhileHeldCancelsTheTurn() {
        val autoplay = WhatsNewAutoplay(count = 4)
        autoplay.ranOut(0, held = true)
        autoplay.select(2)
        assertFalse(autoplay.turnIfDue(held = false))
        assertEquals(2, autoplay.selection)
        assertTrue(autoplay.turnedByHand)
    }

    @Test
    fun theStartItemIsClamped() {
        assertEquals(3, WhatsNewAutoplay(count = 4, start = 9).selection)
        assertEquals(0, WhatsNewAutoplay(count = 0, start = 2).selection)
    }

    @Test
    fun theTimetableRestsOnTheNextDepartureAndRollsOnTheBeat() {
        val departures = WhatsNewSamples.timetableDepartures
        fun resting(beat: Boolean) = TimetableAnchor.nextIndex(departures, WhatsNewSamples.timetableNow(beat))?.let { departures[it].text }
        assertEquals("09:44", resting(beat = false))
        assertEquals("09:50", resting(beat = true))
    }
}
