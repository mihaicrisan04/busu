package com.mihaicrisan.busucluj.feature.onboarding

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The two glyphs onboarding needs, built in code so the flow ships no drawables. */
internal object OnboardingIcons {
    val Locate by icon("M21,3L3,10.53v0.98l6.84,2.65L12.48,21h0.98L21,3z")
    val ArrowForward by icon("M12,4l-1.41,1.41L16.17,11H4v2h12.17l-5.58,5.59L12,20l8,-8z")
}

private fun icon(vararg pathData: String) = lazy {
    ImageVector.Builder(
        name = "OnboardingIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        pathData.forEach { addPath(PathParser().parsePathString(it).toNodes(), fill = SolidColor(Color.Black)) }
    }.build()
}
