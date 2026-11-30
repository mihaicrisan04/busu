package com.mihaicrisan.busucluj.feature.whatsnew

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.design.StatusIllustration
import com.mihaicrisan.busucluj.feature.schedules.BusuIcons
import com.mihaicrisan.busucluj.map.MapIcons
import com.mihaicrisan.busucluj.ui.AppIcons

/** Older items' glyphs, reusing the app's own icons where one exists, and the lock screen's status icons. Twin of iOS `WhatsNewItemIcon`. */
internal object WhatsNewIcons {
    private const val SPARKLES =
        "M19,9l1.25,-2.75L23,5l-2.75,-1.25L19,1l-1.25,2.75L15,5l2.75,1.25L19,9zM11.5,9.5L9,4 6.5,9.5 1,12l5.5,2.5L9,20" +
            "l2.5,-5.5L17,12l-5.5,-2.5zM19,15l-1.25,2.75L15,19l2.75,1.25L19,23l1.25,-2.75L23,19l-2.75,-1.25L19,15z"

    private val Sparkles by icon(SPARKLES)
    private val Bell by icon(
        "M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,16v-5c0,-3.07 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 " +
            "-1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z",
    )
    private val Grid by icon("M3,3h8v8H3zM13,3h8v8h-8zM3,13h8v8H3zM13,13h8v8h-8z")

    /** The status bar's full wifi, on the lock screen graphic. */
    val Wifi by icon("M12.01,21.49L23.64,7c-0.45,-0.34 -4.93,-4 -11.64,-4C5.28,3 0.81,6.66 0.36,7l11.63,14.49 0.01,0.01 0.01,-0.01z")

    /** The status bar's full battery. */
    val Battery by icon(
        "M15.67,4H14V2h-4v2H8.33C7.6,4 7,4.6 7,5.33v15.33C7,21.4 7.6,22 8.33,22h7.33c0.74,0 1.34,-0.6 1.34,-1.33V5.33C17,4.6 16.4,4 15.67,4z",
    )

    /** Every id in `WHATS_NEW_ICONS`; `bun scripts/whats-new.ts --check` fails on a missing one. */
    private val byId: Map<String, ImageVector> by lazy {
        mapOf(
            "locate" to MapIcons.Locate,
            "stop" to SettingsIcons.Pin,
            "favorite" to StatusIllustration.NO_FAVORITES.glyph,
            "night" to StatusIllustration.ASLEEP.glyph,
            "language" to SettingsIcons.Language,
            "timetable" to StatusIllustration.NO_TIMETABLE.glyph,
            "map" to AppIcons.Map,
            "bus" to SettingsIcons.Bus,
            "notification" to Bell,
            "widget" to Grid,
            "ticket" to SettingsIcons.Ticket,
            "offline" to StatusIllustration.OFFLINE.glyph,
            "search" to BusuIcons.Search,
            "settings" to MapIcons.Settings,
            "new" to Sparkles,
        )
    }

    fun forId(id: String): ImageVector = byId[id] ?: Sparkles
}

private fun icon(pathData: String) = lazy {
    ImageVector.Builder(
        name = "WhatsNewIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(PathParser().parsePathString(pathData).toNodes(), fill = SolidColor(Color.Black)).build()
}
