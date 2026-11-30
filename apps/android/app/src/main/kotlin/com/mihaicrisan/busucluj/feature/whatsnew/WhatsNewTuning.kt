package com.mihaicrisan.busucluj.feature.whatsnew

import kotlinx.serialization.Serializable

/**
 * The What's New sheet's content and timing. Release builds always ship these
 * defaults; debug builds tune them live from Settings → Developer → What's New
 * or the tune button on the sheet itself. Twin of iOS `WhatsNewTuning`.
 */
@Serializable
data class WhatsNewTuning(
    /** One page per item, at most this many (`WHATS_NEW_MAX_ITEMS`): 1.3's four, or a release's own plus older ones for someone who skipped one. */
    val itemCap: Int = 4,
    /** How long the map stays settled before the sheet comes up, in milliseconds. */
    val showDelayMillis: Int = 800,
    /** How long a tab takes to fill the first time its item shows, before the sheet turns to the next. */
    val fillMillis: Int = 8000,
    /** When, into the fill, the graphic plays its one beat. */
    val beatAtMillis: Int = 2500,
    /** Reads the copy as this reader; null follows Busu+ access. */
    val variant: WhatsNewVariant? = null,
    /** The item the sheet opens on, from 0. */
    val startItem: Int = 0,
    val demo: WhatsNewDemo = WhatsNewDemo.OFF,
)

/** Sample content for tuning on a device before a release has highlights. */
enum class WhatsNewDemo {
    /** The real bundled feed. */
    OFF,
    ONE,
    THREE,
    FOUR,

    /** Long Romanian lines, to see wrapping. */
    LONG,

    /** Two releases merged, as for someone who skipped one. */
    SKIPPED,
}
