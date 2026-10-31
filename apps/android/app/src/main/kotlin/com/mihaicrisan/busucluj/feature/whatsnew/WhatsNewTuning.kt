package com.mihaicrisan.busucluj.feature.whatsnew

import com.mihaicrisan.busucluj.data.SemanticVersion
import com.mihaicrisan.busucluj.design.StampTone
import kotlinx.serialization.Serializable

/**
 * The What's New sheet's look and timing. Release builds always ship these
 * defaults; debug builds tune them live from Settings → Developer → What's New
 * or the tune button on the sheet itself. Twin of iOS `WhatsNewTuning`.
 */
@Serializable
data class WhatsNewTuning(
    val stamp: WhatsNewStamp = WhatsNewStamp.BUS,
    val tone: StampTone = StampTone.PURPLE,
    val heroSize: Float = 120f,
    val versionStyle: VersionStyle = VersionStyle.AUTO,
    val iconSize: Float = 30f,
    val reveal: Boolean = true,
    /** Delay between rows as they reveal, in milliseconds. */
    val staggerMillis: Int = 60,
    /** Three rows fit without scrolling on a phone; a fourth makes the sheet scroll. */
    val itemCap: Int = 3,
    /** How long the map stays settled before the sheet comes up, in milliseconds. */
    val showDelayMillis: Int = 800,
    val demo: WhatsNewDemo = WhatsNewDemo.OFF,
) {
    /** What the stamp says about the version. */
    enum class VersionStyle {
        /** "2" for a major release, "1.2" otherwise. */
        AUTO,
        MAJOR_MINOR,
        NONE,
        ;

        fun label(version: String): String? {
            val parsed = SemanticVersion.parse(version) ?: return null
            return when (this) {
                AUTO -> parsed.short
                MAJOR_MINOR -> "${parsed.major}.${parsed.minor}"
                NONE -> null
            }
        }
    }
}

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
