package com.mihaicrisan.busucluj.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Tab-bar glyphs not covered by the feature icon sets (Material Symbols paths). */
object AppIcons {
    val Map by icon(
        "M20.5,3l-0.16,0.03L15,5.1 9,3 3.36,4.9C3.15,4.97 3,5.15 3,5.38v15.12c0,0.28 0.22,0.5 0.5,0.5l0.16,-0.03L9,18.9l6,2.1 " +
            "5.64,-1.9c0.21,-0.07 0.36,-0.25 0.36,-0.48V3.5c0,-0.28 -0.22,-0.5 -0.5,-0.5zM15,19l-6,-2.11V5l6,2.11V19z",
    )
}

private fun icon(vararg pathData: String) = lazy {
    ImageVector.Builder(
        name = "AppIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        pathData.forEach { addPath(PathParser().parsePathString(it).toNodes(), fill = SolidColor(Color.Black)) }
    }.build()
}
