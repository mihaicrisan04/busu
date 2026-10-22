package com.mihaicrisan.busucluj.feature.schedules

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The glyphs the schedules and search screens need. Built in code rather than as
 * drawables so they stay inside this feature's package (the icon set the design
 * system ships is mode glyphs only).
 */
object BusuIcons {
    val ChevronRight by icon("M8.59,16.59 13.17,12 8.59,7.41 10,6l6,6 -6,6z")
    val ChevronDown by icon("M7.41,8.59 12,13.17 16.59,8.59 18,10l-6,6 -6,-6z")
    val Close by icon("M19,6.41 17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z")
    val ClearCircle by icon(
        "M12,2C6.47,2 2,6.47 2,12s4.47,10 10,10 10,-4.47 10,-10S17.53,2 12,2zM17,15.59 15.59,17 12,13.41 " +
            "8.41,17 7,15.59 10.59,12 7,8.41 8.41,7 12,10.59 15.59,7 17,8.41 13.41,12z",
    )
    val Backspace by icon(
        "M22,3H7c-0.69,0 -1.23,0.35 -1.59,0.88L0,12l5.41,8.11c0.36,0.53 0.9,0.89 1.59,0.89h15c1.1,0 2,-0.9 2,-2V5c0,-1.1 " +
            "-0.9,-2 -2,-2zM19,15.59 17.59,17 14,13.41 10.41,17 9,15.59 12.59,12 9,8.41 10.41,7 14,10.59 17.59,7 19,8.41 " +
            "15.41,12z",
    )
    val Search by icon(
        "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 " +
            "3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 " +
            "11.99,14 9.5,14z",
    )
    val Clock by icon(
        "M11.99,2C6.47,2 2,6.48 2,12s4.47,10 9.99,10C17.52,22 22,17.52 22,12S17.52,2 11.99,2zM12,20c-4.42,0 -8,-3.58 " +
            "-8,-8s3.58,-8 8,-8 8,3.58 8,8 -3.58,8 -8,8zM12.5,7H11v6l5.25,3.15 0.75,-1.23 -4.5,-2.67z",
    )

    /** The boarding pin: a ring with a filled core, echoing the stops timeline dot. */
    val StopDot by icon(
        "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 " +
            "8,-8 8,3.59 8,8 -3.59,8 -8,8z",
        "M12,7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5 5,-2.24 5,-5 -2.24,-5 -5,-5z",
    )
}

private fun icon(vararg pathData: String) = lazy {
    ImageVector.Builder(
        name = "BusuIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        pathData.forEach { addPath(PathParser().parsePathString(it).toNodes(), fill = SolidColor(Color.Black)) }
    }.build()
}
