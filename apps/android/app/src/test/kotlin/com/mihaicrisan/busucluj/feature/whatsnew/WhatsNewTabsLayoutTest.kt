package com.mihaicrisan.busucluj.feature.whatsnew

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsNewTabsLayoutTest {
    private fun assertDp(expected: Dp, actual: Dp) = assertEquals(expected.value, actual.value, 0.01f)

    /** What shows of the open pill's insides (the number, if it stays, then the label): start and end, from the pill's leading edge. */
    private fun PillLayout.content(): Pair<Dp, Dp> {
        val number = PillLayout.Inset + openOffset
        val label = number + PillLayout.NumberSlot + PillLayout.LabelGap
        return (if (numbered) number else label) to label + labelSlot
    }

    /** The pill as the tabs lay out a label [natural] wide at full size, its width at a scale given by [widthAt]. */
    private fun layout(stretched: Dp, natural: Dp, widthAt: (Float) -> Dp = { natural * it }): PillLayout {
        val fit = PillLayout.fit(stretched, widthAt)
        return PillLayout(stretched, widthAt(fit.scale), fit.numbered)
    }

    private val fourTabs = PillLayout.stretched(320.dp, 4)

    @Test
    fun theClosedPillCentresItsNumber() {
        assertDp(PillLayout.Height, PillLayout.Inset * 2 + PillLayout.NumberSlot)
    }

    @Test
    fun theCurrentPillTakesTheRowLessTheCircles() {
        assertDp(260.dp, PillLayout.stretched(372.dp, 3))
        assertDp(204.dp, PillLayout.stretched(372.dp, 4))
        assertDp(PillLayout.Height, PillLayout.stretched(100.dp, 4))
    }

    @Test
    fun aShortLabelSitsCentredInFull() {
        val stretched = PillLayout.stretched(372.dp, 3)
        assertEquals(PillLayout.LabelFit(1f, numbered = true), PillLayout.fit(stretched) { 50.dp * it })
        val layout = layout(stretched, 50.dp)
        assertDp(50.dp, layout.labelSlot)
        val (start, end) = layout.content()
        assertDp(start, stretched - end)
    }

    @Test
    fun aLongLabelShrinksBesideTheNumberBeforeItTruncates() {
        val room = PillLayout.roomFor(fourTabs)
        val fit = PillLayout.fit(fourTabs) { room * 1.1f * it }
        assertEquals(0.9f, fit.scale, 0.0001f)
        assertTrue(fit.numbered)
    }

    @Test
    fun textWiderThanItsSizeSaysShrinksUntilItsMeasuredWidthFits() {
        val room = PillLayout.roomFor(fourTabs)
        val widthAt = { scale: Float -> room * 1.1f * scale + 4.dp }
        val fit = PillLayout.fit(fourTabs, widthAt)
        assertTrue(widthAt(fit.scale) <= room)
        assertTrue(widthAt(fit.scale + 0.01f) > room)
        assertTrue(fit.numbered)
    }

    @Test
    fun aLabelTooLongBesideTheNumberTakesItsPlace() {
        val room = PillLayout.roomFor(fourTabs)
        val natural = room * 1.4f
        val fit = PillLayout.fit(fourTabs) { natural * it }
        assertFalse(fit.numbered)
        val layout = layout(fourTabs, natural)
        assertTrue(layout.labelSlot <= PillLayout.roomFor(fourTabs, numbered = false))
        val (start, end) = layout.content()
        assertDp(start, fourTabs - end)
        assertTrue(start >= PillLayout.Inset)
    }

    @Test
    fun aLabelTooLongEvenInTheNumbersPlaceStopsShrinkingAndTruncates() {
        val room = PillLayout.roomFor(fourTabs, numbered = false)
        val natural = room * 2
        assertEquals(PillLayout.LabelFit(PillLayout.MinLabelScale, numbered = false), PillLayout.fit(fourTabs) { natural * it })
        assertDp(room, layout(fourTabs, natural).labelSlot)
    }

    @Test
    fun numberAndLabelNeverReachPastThePillsInset() {
        for (row in listOf(280.dp, 320.dp, 372.dp, 600.dp)) {
            for (count in 1..5) {
                val stretched = PillLayout.stretched(row, count)
                for (natural in listOf(0.dp, 20.dp, 80.dp, 150.dp, 220.dp, 400.dp)) {
                    val (start, end) = layout(stretched, natural).content()
                    assertTrue("row $row, $count pills, label $natural: starts at $start", start >= PillLayout.Inset)
                    assertTrue("row $row, $count pills, label $natural: ends at $end of $stretched", end <= stretched - PillLayout.Inset + 0.01.dp)
                }
            }
        }
    }
}
