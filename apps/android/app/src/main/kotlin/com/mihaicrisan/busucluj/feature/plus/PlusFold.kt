package com.mihaicrisan.busucluj.feature.plus

/**
 * How tightly the paywall's first screen sits, so shorter phones still show
 * the whole yearly card and a hint of the line under it. Tall phones keep the
 * roomy layout ([squeeze] 0); the shorter the screen, the closer to 1. Values
 * in dp, the same as iOS `PlusFold`.
 */
data class PlusFold(val squeeze: Float = 0f) {
    /** Of the art's width-fitted scale. */
    val artScale: Float get() = lerp(1f, 0.88f)

    /** Negative tucks the title into the empty bottom of the art. */
    val titleGap: Float get() = lerp(20f, -10f)
    val lineGap: Float get() = lerp(6f, 2f)
    val dotsGap: Float get() = lerp(12f, 8f)
    val heroBottom: Float get() = lerp(128f, 120f)

    val cardVerticalPadding: Float get() = lerp(20f, 14f)
    val ticketsGap: Float get() = lerp(10f, 6f)
    val continueGap: Float get() = lerp(20f, 14f)
    val perksGap: Float get() = lerp(18f, 12f)

    /** How much shorter the hero is than the roomy one. */
    fun heroSaving(artHeight: Float): Float = artHeight * (Roomy.artScale - artScale) + (Roomy.titleGap - titleGap) +
        (Roomy.lineGap - lineGap) + (Roomy.dotsGap - dotsGap) + (Roomy.heroBottom - heroBottom)

    /** How much shorter the plan card is than the roomy one. */
    val cardSaving: Float
        get() = 2 * (Roomy.cardVerticalPadding - cardVerticalPadding) + (Roomy.ticketsGap - ticketsGap) +
            (Roomy.continueGap - continueGap) + (Roomy.perksGap - perksGap)

    private fun lerp(roomy: Float, tight: Float) = roomy + (tight - roomy) * squeeze

    companion object {
        private val Roomy = PlusFold()
        private val Tightest = PlusFold(1f)

        /** Room wanted under the yearly card: a margin and the renewal note's first line. */
        const val ROOM_BELOW_CARD = 44f

        /**
         * The squeeze that fits the yearly card above the fold. [roomyHero] is the
         * hero's height at squeeze 0, less where the cards overlap it; [roomyCard]
         * and [artHeight] are the yearly card's and the art's heights at squeeze 0.
         */
        fun fitting(screen: Float, roomyHero: Float, roomyCard: Float, artHeight: Float): PlusFold {
            val overflow = roomyHero + roomyCard + ROOM_BELOW_CARD - screen
            val range = Tightest.heroSaving(artHeight) + Tightest.cardSaving
            return PlusFold((overflow / range).coerceIn(0f, 1f))
        }
    }
}
