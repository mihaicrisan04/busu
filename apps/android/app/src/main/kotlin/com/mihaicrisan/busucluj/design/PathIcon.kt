package com.mihaicrisan.busucluj.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** A 24dp glyph from Material-style path data, filled and tinted by its `Icon`, built on first use so screens ship no drawables. */
internal fun pathIcon(vararg pathData: String): Lazy<ImageVector> = lazy {
    ImageVector.Builder(
        name = "PathIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        pathData.forEach { addPath(PathParser().parsePathString(it).toNodes(), fill = SolidColor(Color.Black)) }
    }.build()
}
