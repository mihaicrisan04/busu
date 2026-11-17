package com.mihaicrisan.busucluj.feature.plus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same cases as iOS `PlusFoldTests`. */
class PlusFoldTest {
    private val roomyHero = 479f
    private val roomyCard = 373f
    private val artHeight = 329f

    private fun fold(screen: Float) = PlusFold.fitting(screen, roomyHero, roomyCard, artHeight)

    private fun cardBottom(fold: PlusFold) = roomyHero - fold.heroSaving(artHeight) + roomyCard - fold.cardSaving

    @Test
    fun `tall phones keep the roomy layout`() {
        assertEquals(PlusFold(), fold(956f))
    }

    @Test
    fun `shorter phones squeeze just enough for the card and the note`() {
        for (screen in listOf(874f, 844f, 812f)) {
            val fold = fold(screen)
            assertTrue(fold.squeeze > 0 && fold.squeeze < 1)
            assertEquals(screen, cardBottom(fold) + PlusFold.ROOM_BELOW_CARD, 0.5f)
        }
    }

    @Test
    fun `the shorter the screen, the tighter`() {
        assertTrue(fold(844f).squeeze > fold(874f).squeeze)
    }

    @Test
    fun `the squeeze stops at the tightest layout`() {
        assertEquals(1f, fold(600f).squeeze)
        assertTrue(PlusFold(1f).titleGap < 0)
        assertTrue(PlusFold(1f).artScale > 0.85f)
    }
}
