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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.City
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.TransitPalette
import com.mihaicrisan.busucluj.live.LiveContent
import com.mihaicrisan.busucluj.live.LiveNotificationPreview
import com.mihaicrisan.busucluj.live.LiveNotificationShape
import com.mihaicrisan.busucluj.plus.PlusSlide
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.widget.BoardWidgetPreview
import com.mihaicrisan.busucluj.widget.BusuWidget
import com.mihaicrisan.busucluj.widget.StationWidgetPreview
import com.mihaicrisan.busucluj.widget.WidgetSamples
import com.mihaicrisan.busucluj.widget.widgetShadow

/** The art is drawn on this canvas and scaled to the screen. */
internal val HeroArtWidth = 440.dp
internal val HeroArtHeight = 360.dp

/** Where a widget breaks out of the phone, and how wide it is there. */
private val PopTop = 150.dp
private val PopWidgetWidth = 384.dp
private val PopShadow = 12.dp

/**
 * The notifications sit higher than a widget, near the top of the screen as the shade
 * shows them, but never under the paywall's top bar: with a tall bar they move down,
 * the watched station's phone with them.
 */
private val FollowTop = 68.dp
private val StationWatchPhoneTop = 24.dp
private val StationWatchTop = 90.dp
private val NotificationWidth = 406.dp

/** Room kept between the paywall's top bar and the first thing the art shows under it. */
private val UnderBarGap = 8.dp

/**
 * A slide's art, like the iOS hero: a Pixel cut by the edge of the canvas, with
 * the real Busu widget or notification breaking out of it at close to its real
 * size. Everything is laid out in canvas dp, [scale]d through the density;
 * the widgets are the launcher's own views, so they're sized in real dp instead.
 * [barHeight] is how much of the art's top the paywall's top bar covers, in screen dp.
 */
@Composable
fun PlusHeroArt(slide: PlusSlide, scale: Float, barHeight: Dp, modifier: Modifier = Modifier) {
    val underBar = barHeight / scale + UnderBarGap
    Box(modifier.size(HeroArtWidth * scale, HeroArtHeight * scale).clipToBounds()) {
        when (slide) {
            PlusSlide.STATION -> {
                OnCanvas(scale) { HomeScreen() }
                PoppedWidget(scale) { StationWidgetPreview(sample = WidgetSamples.mihaiViteazu(), width = it) }
            }

            PlusSlide.WIDGETS -> {
                OnCanvas(scale) { HomeScreen() }
                PoppedWidget(scale) { BoardWidgetPreview(BusuWidget.TWO_LINES, WidgetSamples.twoLines, width = it) }
            }

            PlusSlide.LOCK_SCREEN -> OnCanvas(scale) { LockScreen(notificationTop = max(FollowTop, underBar)) }
            PlusSlide.LIVE -> OnCanvas(scale) { StationWatch(phoneTop = max(StationWatchPhoneTop, underBar - StatusRowTop)) }
            PlusSlide.ICONS -> OnCanvas(scale) { Icons() }
        }
    }
}

/** [content] laid out on the 440 dp canvas, shrunk or grown to the screen by [scale]. */
@Composable
private fun OnCanvas(scale: Float, content: @Composable BoxScope.() -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density * scale, fontScale = 1f)) {
        Box(Modifier.fillMaxSize(), content = content)
    }
}

/** A widget breaking out of the phone at [PopTop], [content] drawn [PopWidgetWidth] wide on the canvas. */
@Composable
private fun BoxScope.PoppedWidget(scale: Float, content: @Composable (width: Dp) -> Unit) {
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .padding(top = PopTop * scale)
            .widgetShadow(radius = PopShadow * scale, offset = DpOffset(0.dp, PopShadow * scale / 2)),
    ) {
        content(PopWidgetWidth * scale)
    }
}

/** The phone from the top, its home screen dissolving into the hero before the canvas ends. */
@Composable
private fun BoxScope.HomeScreen(
    @DrawableRes wallpaper: Int = if (Busu.colors.isDark) R.drawable.plus_wallpaper_dark else R.drawable.plus_wallpaper_light,
    top: Dp = (-64).dp,
    screen: @Composable BoxScope.() -> Unit = {},
) {
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0.64f to Color.Black, 0.96f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
    ) {
        HeroPhone(wallpaper, Modifier.align(Alignment.TopCenter).offset(y = top), screen)
    }
}

/** The phone from the bottom, its lock screen shortcuts showing, a followed bus's notification over it. */
@Composable
private fun BoxScope.LockScreen(notificationTop: Dp) {
    HeroPhone(
        wallpaper = R.drawable.plus_wallpaper_dark,
        modifier = Modifier.align(Alignment.TopCenter).offset(y = HeroArtHeight - PhoneHeight),
    ) {
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LockButton(PlusIcons.Flashlight)
            LockButton(PlusIcons.Camera)
        }
    }
    val resources = LocalResources.current
    PoppedNotification(
        content = remember(resources) { WidgetSamples.followedBus(resources) },
        action = stringResource(R.string.live_stop_following),
        top = notificationTop,
    )
}

/** The phone from [phoneTop] with its status bar and the live chip, a watched station's notification over it. */
@Composable
private fun BoxScope.StationWatch(phoneTop: Dp) {
    val resources = LocalResources.current
    val content = remember(resources) { WidgetSamples.stationWatch(resources) }
    HomeScreen(wallpaper = R.drawable.plus_wallpaper_dark, top = phoneTop) {
        StatusBar(chip = content.chip)
    }
    PoppedNotification(
        content,
        action = stringResource(R.string.live_stop_watching),
        top = phoneTop + (StationWatchTop - StationWatchPhoneTop),
    )
}

@Composable
private fun BoxScope.PoppedNotification(content: LiveContent, action: String, top: Dp) {
    LiveNotificationPreview(
        content = content,
        action = action,
        width = NotificationWidth,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = top)
            .widgetShadow(LiveNotificationShape, PopShadow, DpOffset(0.dp, PopShadow / 2)),
    )
}

/** The clock and, beside it, the live notification's chip, level with the punch hole. */
@Composable
private fun BoxScope.StatusBar(chip: String?) {
    val type = TextStyle(fontFamily = FontFamily.Default, color = Color.White)
    Row(
        modifier = Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = PunchHoleCentre - ChipHeight / 2).height(ChipHeight),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(StationTimes.clockTime(WidgetSamples.now, City.zone), style = type.copy(fontSize = 13.sp))
        if (chip != null) {
            Row(
                modifier = Modifier
                    .height(ChipHeight)
                    .background(TransitPalette.PurpleLight.mid, CircleShape)
                    .padding(start = 4.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(14.dp).background(Color.White.copy(alpha = 0.2f), CircleShape))
                Text(chip, style = type.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium))
            }
        }
    }
}

private val ChipHeight = 22.dp

@Composable
private fun LockButton(icon: ImageVector) {
    Box(Modifier.size(48.dp).background(Color.White.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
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

/** A Pixel's proportions (Paper's 322 × 700 mock): device colours, not app tokens. */
private val PhoneWidth = 344.dp
private val PhoneHeight = PhoneWidth * (700f / 322f)
private val PhoneBezel = PhoneWidth * 0.0186f
private val PhoneBody = Color(0xFF0D0D10)
private val PhoneRim = Color(0xFF3B3B42)
private val PunchHole = 14.dp

/** The punch hole's centre, from the top of the screen. */
private val PunchHoleCentre = 18.dp

/** The top of the status bar's live chip, from the top of the phone. */
private val StatusRowTop = PhoneBezel + PunchHoleCentre - ChipHeight / 2

/** A phone 344 dp wide showing [wallpaper] under its punch hole, with [screen] drawn over it. */
@Composable
private fun HeroPhone(
    @DrawableRes wallpaper: Int,
    modifier: Modifier = Modifier,
    screen: @Composable BoxScope.() -> Unit = {},
) {
    val body = RoundedCornerShape(PhoneWidth * 0.143f)
    Box(
        modifier
            // taller than the canvas: it hangs past the edge instead of shrinking
            .wrapContentHeight(Alignment.Top, unbounded = true)
            .size(PhoneWidth, PhoneHeight)
            .background(PhoneBody, body)
            .border(1.5.dp, PhoneRim, body)
            .padding(PhoneBezel)
            .clip(RoundedCornerShape(PhoneWidth * 0.124f)),
    ) {
        Image(painterResource(wallpaper), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = PunchHoleCentre - PunchHole / 2)
                .size(PunchHole)
                .background(PhoneBody, CircleShape),
        )
        screen()
    }
}

@PreviewLightDark
@Composable
private fun PlusHeroArtPreview() {
    BusuTheme {
        Column(Modifier.background(PlusPalette.hero)) {
            PlusSlide.entries.forEach { PlusHeroArt(it, scale = 0.6f, barHeight = 0.dp) }
        }
    }
}
