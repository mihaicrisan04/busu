package com.mihaicrisan.busucluj.feature.whatsnew

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.design.StatusIllustration
import com.mihaicrisan.busucluj.feature.schedules.BusuIcons
import com.mihaicrisan.busucluj.feature.settings.SettingsIcons
import com.mihaicrisan.busucluj.map.MapIcons
import com.mihaicrisan.busucluj.ui.AppIcons

/** The row glyphs, reusing the app's own icons where one exists. Twin of iOS `WhatsNewItemIcon`. */
internal object WhatsNewIcons {
    const val SPARKLES =
        "M19,9l1.25,-2.75L23,5l-2.75,-1.25L19,1l-1.25,2.75L15,5l2.75,1.25L19,9zM11.5,9.5L9,4 6.5,9.5 1,12l5.5,2.5L9,20" +
            "l2.5,-5.5L17,12l-5.5,-2.5zM19,15l-1.25,2.75L15,19l2.75,1.25L19,23l1.25,-2.75L23,19l-2.75,-1.25L19,15z"

    private val Sparkles by icon(SPARKLES)
    private val Pin by icon(
        "M12,2C8.13,2 5,5.13 5,9c0,5.25 7,13 7,13s7,-7.75 7,-13c0,-3.87 -3.13,-7 -7,-7zM12,11.5c-1.38,0 -2.5,-1.12 " +
            "-2.5,-2.5s1.12,-2.5 2.5,-2.5 2.5,1.12 2.5,2.5 -1.12,2.5 -2.5,2.5z",
    )
    private val Bell by icon(
        "M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,16v-5c0,-3.07 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 " +
            "-1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z",
    )
    private val Grid by icon("M3,3h8v8H3zM13,3h8v8h-8zM3,13h8v8H3zM13,13h8v8h-8z")

    /** Every id in `WHATS_NEW_ICONS`; `bun scripts/whats-new.ts --check` fails on a missing one. */
    private val byId: Map<String, ImageVector> by lazy {
        mapOf(
            "locate" to MapIcons.Locate,
            "stop" to Pin,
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
