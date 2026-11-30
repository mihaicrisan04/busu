package com.mihaicrisan.busucluj.feature.onboarding

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The glyphs onboarding needs, built in code so the flow ships no drawables. */
internal object OnboardingIcons {
    val Locate by icon("M21,3L3,10.53v0.98l6.84,2.65L12.48,21h0.98L21,3z")

    /** Material "near_me_disabled": the locate arrow, struck through. */
    val LocateOff by icon(
        "M12,6.34L21,3l-3.34,9L12,6.34z",
        "M22.61,19.78L4.22,1.39L2.81,2.81l5.07,5.07L3,9.69v1.41l7.07,2.83L12.9,21h1.41l1.81,-4.88l5.07,5.07L22.61,19.78z",
    )

    /** Three rounded bars rising steeply, 4 wide and 8, 12, 16 tall. */
    val Chart by icon(bar(x = 4, top = 12), bar(x = 10, top = 8), bar(x = 16, top = 4))

    val ArrowForward by icon("M12,4l-1.41,1.41L16.17,11H4v2h12.17l-5.58,5.59L12,20l8,-8z")
}

/** A 4-wide bar standing on y = 20 from [top], its corners rounded by 1.5. */
private fun bar(x: Int, top: Int) =
    "M${x + 1.5},${top}h1a1.5,1.5 0,0 1,1.5 1.5V18.5a1.5,1.5 0,0 1,-1.5 1.5h-1a1.5,1.5 0,0 1,-1.5 -1.5V${top + 1.5}a1.5,1.5 0,0 1,1.5 -1.5z"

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
