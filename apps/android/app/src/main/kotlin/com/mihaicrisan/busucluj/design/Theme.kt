package com.mihaicrisan.busucluj.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.mihaicrisan.busucluj.R

/**
 * Nunito — the rounded voice, bold included. Mirrors iOS's app-wide SF Rounded.
 * Small captions opt out to the platform font (see [BusuTypography]).
 */
val Nunito = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal),
    Font(R.font.nunito_medium, FontWeight.Medium),
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)

/**
 * Rounded everywhere except the two smallest label/body roles, which stay on the
 * platform font — the same opt-out iOS makes for dense secondary captions.
 */
private val BusuTypography: Typography
    get() {
        val base = Typography()
        return Typography(
            displayLarge = base.displayLarge.copy(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold),
            displayMedium = base.displayMedium.copy(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold),
            displaySmall = base.displaySmall.copy(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold),
            headlineLarge = base.headlineLarge.copy(fontFamily = Nunito, fontWeight = FontWeight.Bold),
            headlineMedium = base.headlineMedium.copy(fontFamily = Nunito, fontWeight = FontWeight.Bold),
            headlineSmall = base.headlineSmall.copy(fontFamily = Nunito, fontWeight = FontWeight.Bold),
            titleLarge = base.titleLarge.copy(fontFamily = Nunito, fontWeight = FontWeight.Bold),
            titleMedium = base.titleMedium.copy(fontFamily = Nunito, fontWeight = FontWeight.SemiBold),
            titleSmall = base.titleSmall.copy(fontFamily = Nunito, fontWeight = FontWeight.SemiBold),
            bodyLarge = base.bodyLarge.copy(fontFamily = Nunito),
            bodyMedium = base.bodyMedium.copy(fontFamily = Nunito),
            labelLarge = base.labelLarge.copy(fontFamily = Nunito, fontWeight = FontWeight.SemiBold),
            labelMedium = base.labelMedium.copy(fontFamily = Nunito, fontWeight = FontWeight.Medium),
            bodySmall = base.bodySmall,
            labelSmall = base.labelSmall,
        )
    }

private val BusuShapes = Shapes(
    extraSmall = RoundedCornerShape(DS.Radii.pill),
    small = RoundedCornerShape(DS.Radii.pill),
    medium = RoundedCornerShape(DS.Radii.badge),
    large = RoundedCornerShape(DS.Radii.card),
    extraLarge = RoundedCornerShape(DS.Radii.cardFrame),
)

/**
 * The brand accent is the trolleybus shade of the active theme and tone. On dark
 * the shades are light, so content on top of them is the tone's ink rather than white.
 */
private fun lightScheme(shades: ModeShades) = lightColorScheme(
    primary = shades.trolleybus,
    onPrimary = Color.White,
    primaryContainer = shades.bus,
    onPrimaryContainer = Color.White,
    secondary = shades.tram,
    onSecondary = Color.White,
    background = LightBusuColors.screen,
    onBackground = Color(0xFF111114),
    surface = LightBusuColors.cardInterior,
    onSurface = Color(0xFF111114),
    surfaceVariant = Color(0xFFE5E5EA),
    onSurfaceVariant = Color(0xFF6C6C70),
    outline = Color(0xFFC7C7CC),
    outlineVariant = LightBusuColors.cardBorder,
)

private fun darkScheme(shades: ModeShades, ink: Color) = darkColorScheme(
    primary = shades.trolleybus,
    onPrimary = ink,
    primaryContainer = shades.tram,
    onPrimaryContainer = ink,
    secondary = shades.bus,
    onSecondary = ink,
    background = DarkBusuColors.screen,
    onBackground = Color(0xFFF5F5F7),
    surface = DarkBusuColors.cardInterior,
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFF9A9AA0),
    outline = Color(0xFF48484A),
    outlineVariant = DarkBusuColors.cardBorder,
)

val LocalBusuColors = staticCompositionLocalOf { LightBusuColors }

/** Accessor for the Busu-specific colours Material 3 has no slot for. */
object Busu {
    val colors: BusuColors
        @Composable @ReadOnlyComposable get() = LocalBusuColors.current
}

@Composable
fun BusuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    tone: BrandTone = BrandTone.PURPLE,
    greenTrial: DarkGreenTrial = DarkGreenTrial.SHIPPED,
    content: @Composable () -> Unit,
) {
    val colorScheme = remember(darkTheme, tone, greenTrial) {
        val shades = TransitPalette.shades(tone, darkTheme, greenTrial)
        if (darkTheme) darkScheme(shades, TransitPalette.ink(tone)) else lightScheme(shades)
    }
    CompositionLocalProvider(
        LocalBusuColors provides remember(darkTheme, tone, greenTrial) { busuColors(darkTheme, tone, greenTrial) },
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BusuTypography,
            shapes = BusuShapes,
            content = content,
        )
    }
}
