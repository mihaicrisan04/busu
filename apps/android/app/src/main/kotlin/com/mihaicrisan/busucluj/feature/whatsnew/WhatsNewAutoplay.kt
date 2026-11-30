package com.mihaicrisan.busucluj.feature.whatsnew

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue

/**
 * Which item the sheet shows and when it turns the page on its own: once the
 * current item's first fill runs out, unless something holds it (a finger on
 * the sheet, TalkBack, a sheet not settled open), and never past the last.
 * An item's fill plays once: leaving it or tapping its action completes it, so
 * a revisit never turns the page. Pure, so the rules are unit-tested; the sheet
 * draws the fills.
 */
internal class WhatsNewAutoplay(private val count: Int, start: Int = 0) {
    var selection by mutableIntStateOf(start.coerceIn(0, (count - 1).coerceAtLeast(0)))
        private set

    /** How the current item was reached: a tab, a swipe or Continue (true), or autoplay. */
    var turnedByHand = true
        private set

    private val played = mutableSetOf<Int>()

    /** The item whose first fill ran out while something held the turn. */
    private var due: Int? = null

    fun hasPlayed(index: Int): Boolean = index in played

    /** The item's fill is full without running out: left, an action tapped, or Remove animations. */
    fun complete(index: Int) {
        played += index
    }

    /** Moves to [index], completing the item left; false when there's nowhere to go. */
    fun select(index: Int, byHand: Boolean = true): Boolean {
        if (index == selection || index !in 0 until count) return false
        complete(selection)
        due = null
        turnedByHand = byHand
        selection = index
        return true
    }

    /** The current item's first fill ran out: the page turns now, or once nothing [held] it. */
    fun ranOut(index: Int, held: Boolean): Boolean {
        if (index != selection || index in played) return false
        played += index
        due = index
        return turnIfDue(held)
    }

    /** Turns the page from a fill that ran out under a hold, once the hold lets go; true when it turned. */
    fun turnIfDue(held: Boolean): Boolean = due == selection && !held && select(selection + 1, byHand = false)

    companion object {
        fun saver(count: Int): Saver<WhatsNewAutoplay, Int> = Saver(save = { it.selection }, restore = { WhatsNewAutoplay(count, it) })
    }
}
