package com.mihaicrisan.busucluj.feature.plus

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.TransitMode

/** The art is drawn on this canvas and scaled to the screen. */
internal val HeroArtWidth = 440.dp
internal val HeroArtHeight = 360.dp

/** Where the widget or banner breaks out of the phone. */
private val PopTop = 150.dp
private val PopShadow = 12.dp

/**
 * A slide's art, like the iOS hero: a phone cut by the edge of the canvas, with
 * a Busu widget or the follow banner breaking out of it at close to its real
 * size. Everything inside is laid out in canvas dp, [scale]d through the density.
 */
@Composable
fun PlusHeroArt(slide: PlusHeroSlide, scale: Float, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    Box(modifier.size(HeroArtWidth * scale, HeroArtHeight * scale).clipToBounds()) {
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, fontScale = 1f)) {
            Box(Modifier.fillMaxSize()) {
                when (slide) {
                    PlusHeroSlide.WIDGETS -> HomeScreen { TimetableWidget() }
                    PlusHeroSlide.STATION -> HomeScreen { StationWidget() }
                    PlusHeroSlide.LOCK_SCREEN -> LockScreen()
                    PlusHeroSlide.ICONS -> Icons()
                }
            }
        }
    }
}

@Composable
private fun BoxScope.HomeScreen(widget: @Composable () -> Unit) {
    val wallpaper = if (Busu.colors.isDark) R.drawable.plus_wallpaper_dark else R.drawable.plus_wallpaper_light
    Box(
        Modifier
            .fillMaxSize()
            // the phone dissolves into the hero before the canvas ends
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0.64f to Color.Black, 0.96f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
    ) {
        HeroPhone(wallpaper, Modifier.align(Alignment.TopCenter).offset(y = (-64).dp))
    }
    val shape = RoundedCornerShape(23.dp)
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .padding(top = PopTop)
            .shadow(PopShadow, shape)
            .size(width = 384.dp, height = 180.dp)
            .background(Busu.colors.cardInterior, shape)
            .padding(16.dp),
    ) {
        widget()
    }
}

@Composable
private fun BoxScope.LockScreen() {
    HeroPhone(
        wallpaper = R.drawable.plus_wallpaper_dark,
        modifier = Modifier.align(Alignment.TopCenter).offset(y = HeroArtHeight - PhoneHeight),
    ) {
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 28.dp).padding(bottom = 39.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LockButton(PlusIcons.Flashlight)
            LockButton(PlusIcons.Camera)
        }
    }
    val shape = RoundedCornerShape(24.dp)
    val bus = Busu.colors.forMode(TransitMode.BUS)
    Row(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = PopTop)
            .shadow(PopShadow, shape)
            .width(408.dp)
            .background(Busu.colors.cardInterior, shape)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(Sample.FOLLOWED_LINE, style = plusType(34), color = bus)
        Text(
            text = Sample.FOLLOWED_HEADSIGN,
            style = plusType(16, FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${Sample.MINUTES_AWAY} ${pluralStringResource(R.plurals.sheet_minutes_unit, Sample.MINUTES_AWAY)}",
            style = plusType(22),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun LockButton(icon: ImageVector) {
    Box(Modifier.size(40.dp).background(Color.Black.copy(alpha = 0.32f), CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Icons() {
    Box(Modifier.fillMaxSize()) {
        TiltedIcon(R.drawable.plus_icon_dark, left = 6.dp, top = 176.dp, turn = -8f)
        TiltedIcon(R.drawable.plus_icon_green, left = 314.dp, top = 176.dp, turn = 8f)
        TiltedIcon(R.drawable.plus_icon_purple, left = 110.dp, top = 142.dp, turn = -3f)
        TiltedIcon(R.drawable.plus_icon_gold, left = 210.dp, top = 142.dp, turn = 3f)
    }
}

@Composable
private fun TiltedIcon(@DrawableRes icon: Int, left: Dp, top: Dp, turn: Float) {
    Image(
        painter = painterResource(icon),
        contentDescription = null,
        modifier = Modifier
            .offset(left, top)
            .rotate(turn)
            .shadow(7.dp, RoundedCornerShape(27.dp))
            .size(120.dp),
    )
}

private val PhoneWidth = 344.dp
private val PhoneBezel = PhoneWidth * 0.021f
private val PhoneHeight = (PhoneWidth - PhoneBezel * 2) * (956f / 440f) + PhoneBezel * 2

/** A phone 344 dp wide showing [wallpaper], with [screen] drawn over it. */
@Composable
private fun HeroPhone(
    @DrawableRes wallpaper: Int,
    modifier: Modifier = Modifier,
    screen: @Composable BoxScope.() -> Unit = {},
) {
    val body = RoundedCornerShape(PhoneWidth * 0.161f)
    Box(
        modifier
            // taller than the canvas: it hangs past the edge instead of shrinking
            .wrapContentHeight(Alignment.Top, unbounded = true)
            .size(PhoneWidth, PhoneHeight)
            .background(Color(0xFF0D0D10), body)
            .border(1.5.dp, Color(0xFF3B3B42), body)
            .padding(PhoneBezel)
            .clip(RoundedCornerShape(PhoneWidth * 0.14f)),
    ) {
        Image(painterResource(wallpaper), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        screen()
    }
}

/** The hero's sample data, shaped like the mockups: 09:41 on lines 25 and 35, and the 25 four minutes out. */
private object Sample {
    const val FOLLOWED_LINE = "25"
    const val FOLLOWED_HEADSIGN = "Snagov Nord"
    const val MINUTES_AWAY = 4
    const val STATION = "Piața Mihai Viteazu"

    /** Each line's two terminals and their departures around now: one gone, the next, then two more. */
    val board = listOf(
        "25" to listOf(
            "Clăbucet" to listOf("09:39", "09:44", "09:49", "09:54"),
            "Snagov Nord" to listOf("09:40", "09:46", "09:52", "09:58"),
        ),
        "35" to listOf(
            "Zorilor" to listOf("09:40", "09:46", "09:52", "09:58"),
            "P-ța Gării Sud" to listOf("09:40", "09:46", "09:52", "09:58"),
        ),
    )
    val arrivals = listOf("35" to "4", "9" to "7", "4" to "11")
}

/** The timetable widget: two favourite lines, each terminal's next departures. */
@Composable
private fun TimetableWidget() {
    val primary = MaterialTheme.colorScheme.onSurface
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Sample.board.forEachIndexed { index, (line, terminals) ->
            if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Busu.colors.cardBorder))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(line, style = plusType(17), color = primary)
                Row(Modifier.padding(top = 2.dp)) {
                    terminals.forEach { (terminal, departures) ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(terminal, style = plusType(9, FontWeight.SemiBold), color = secondary, maxLines = 1)
                            Spacer(Modifier.size(6.dp))
                            departures.forEachIndexed { row, time ->
                                Text(
                                    text = time,
                                    style = plusType(13, if (row == 1) FontWeight.ExtraBold else FontWeight.SemiBold)
                                        .copy(fontFeatureSettings = "tnum"),
                                    color = if (row == 1) primary else secondary.copy(alpha = if (row == 0) 0.5f else 1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The station widget: the next buses at one stop, minutes first. */
@Composable
private fun StationWidget() {
    val bus = Busu.colors.forMode(TransitMode.BUS)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Text(Sample.STATION, style = plusType(16), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Sample.arrivals.forEach { (line, minutes) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(line, style = plusType(22), color = bus)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = minutes,
                            style = plusType(40).copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.alignByBaseline(),
                        )
                        Text(
                            text = stringResource(R.string.onboarding_minutes_short),
                            style = plusType(15, FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.alignByBaseline(),
                        )
                    }
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun PlusHeroArtPreview() {
    BusuTheme {
        Column(Modifier.background(PlusPalette.hero)) {
            PlusHeroSlide.entries.forEach { PlusHeroArt(it, scale = 0.6f) }
        }
    }
}
