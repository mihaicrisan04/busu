package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.CircleButton
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.FavoriteStarGlyph
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.feature.status.LockScreenAnnouncement
import com.mihaicrisan.busucluj.live.LiveWatch
import com.mihaicrisan.busucluj.live.LiveWatches
import com.mihaicrisan.busucluj.live.rememberLiveWatchToggle
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * A station's screen: its lines under a pinned header with the station's name,
 * its star and lock screen marks, one "more" menu and the close button. The
 * header is there from the first frame; only the rows wait for data, as
 * skeletons. Opening it puts the station on the lock screen (Settings can turn
 * that off) and the map says so for a moment. In an [AnchoredSheet], [rise] turns the header into the pill at the
 * lowest anchor, and [bottomInset] is the system bar the sheet sits on.
 *
 * Picking an arrival only reports it: the host resolves `arrival.vehicleId`
 * against the live vehicles and falls back to `arrival.routeId` when that bus has
 * just vanished from the feed.
 */
@Composable
fun StationSheet(
    stationName: String,
    stopId: Int,
    linesFor: (Int) -> Flow<List<StationLine>?>,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onArrivalPicked: (StopArrival) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** Back to the screen this one was pushed from; null on the sheet's first screen. */
    onBack: (() -> Unit)? = null,
    rise: SheetRise = SheetRise.Open,
    bottomInset: Dp = 0.dp,
    /** Counted here when given; the map's view model counts the stations it opens. */
    origin: AnalyticsEvent.StopViewOrigin? = null,
) {
    var scrolled by remember(stopId) { mutableStateOf(false) }
    LaunchedEffect(stopId) { origin?.let { Telemetry.track(AnalyticsEvent.StopViewed(it)) } }
    val compactPx = with(LocalDensity.current) { CompactRise.toPx() }
    val compact by remember(rise, compactPx) { derivedStateOf { rise.rise < compactPx } }
    val live = rememberLiveWatchToggle()
    val watch = LiveWatch.Station(stopId, stationName)
    val isWatched = live.isOn(watch)
    val announced by LockScreenAnnouncement.shown.collectAsStateWithLifecycle(null)
    OpenOnLockScreen(watch)
    Column(modifier = modifier.fillMaxSize()) {
        // the two forms cross over the sheet's own opaque surface, switched by
        // how tall the sheet is right now rather than by the anchor it rests at
        Crossfade(targetState = compact, animationSpec = DS.Motion.fade(), label = "station header") { compact ->
            SheetHeader(
                scrolled = scrolled,
                compact = compact,
                onBack = onBack,
                onClose = onClose,
                actions = {
                    StationMenu(
                        isFavorite = isFavorite,
                        isWatched = isWatched,
                        onToggleFavorite = onToggleFavorite,
                        onToggleWatch = { live.toggle(watch) },
                    )
                },
            ) {
                StationTitle(
                    name = stationName,
                    isFavorite = isFavorite,
                    // the map is saying so for a moment: the mark joins the name once it stops
                    isWatched = isWatched && !watch.isSameAs(announced),
                    compact = compact,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Box(Modifier.weight(1f)) {
            StopArrivalsView(
                stopId = stopId,
                stopName = stationName,
                linesFor = linesFor,
                onSelectArrival = onArrivalPicked,
                onRetry = onRetry,
                contentPadding = sheetContentPadding(bottomInset = bottomInset),
                boardTitle = stationName,
                onScrolledChange = { scrolled = it },
            )
            // at the pill, the system bar under the header is plain sheet, not
            // the rows waiting below it
            val surface = Busu.colors.screen
            val risen by rise.progress(0.dp..FadeRise)
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottomInset)
                    .drawBehind { drawRect(surface, alpha = 1f - risen) },
            )
        }
    }
}

/**
 * Opening a station puts it on the lock screen once per screen, not on every
 * return to it, and the map says so. Settings can turn that off; without
 * notifications allowed it stays quiet rather than asking.
 */
@Composable
private fun OpenOnLockScreen(station: LiveWatch.Station) {
    val context = LocalContext.current
    val settings = rememberUserSettings()
    var opened by rememberSaveable(station.stopId) { mutableStateOf(false) }
    LaunchedEffect(station.stopId) {
        if (opened) return@LaunchedEffect
        opened = true
        if (LiveWatches.startOnOpen(context, station, enabled = settings.stationOnLockScreen.first())) {
            LockScreenAnnouncement.show(station)
        }
    }
}

/**
 * The name on one line, shrinking a little before it ellipsizes, so a back
 * arrow never pushes it onto two; then its marks: the star while it's a
 * favourite, the bell while it's on the lock screen.
 */
@Composable
private fun StationTitle(
    name: String,
    isFavorite: Boolean,
    isWatched: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
    ) {
        val style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium
        Text(
            text = name,
            modifier = Modifier.weight(1f, fill = false),
            style = style,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(
                minFontSize = style.fontSize * MIN_TITLE_SCALE,
                maxFontSize = style.fontSize,
                stepSize = 1.sp,
            ),
        )
        if (isFavorite) FavoriteStarGlyph(isFavorite = true, outline = Busu.colors.favorite)
        AnimatedVisibility(
            visible = isWatched,
            enter = scaleIn(DS.Motion.snappy()) + fadeIn(DS.Motion.fade()),
            exit = scaleOut(DS.Motion.snappy()) + fadeOut(DS.Motion.fade()),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_sheet_bell_active),
                contentDescription = stringResource(R.string.sheet_on_lock_screen),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** How far the name shrinks before it ellipsizes. */
private const val MIN_TITLE_SCALE = 0.7f

/** Favourite and the lock screen behind one "more" button. */
@Composable
private fun StationMenu(
    isFavorite: Boolean,
    isWatched: Boolean,
    onToggleFavorite: () -> Unit,
    onToggleWatch: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        CircleButton(onClick = { expanded = true }, contentDescription = stringResource(R.string.sheet_more)) {
            Icon(
                painter = painterResource(R.drawable.ic_sheet_more),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(if (isFavorite) R.string.sheet_remove_favourite else R.string.sheet_add_favourite)) },
                leadingIcon = { FavoriteStarGlyph(isFavorite = isFavorite, outline = MaterialTheme.colorScheme.onSurfaceVariant) },
                onClick = {
                    expanded = false
                    onToggleFavorite()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(if (isWatched) R.string.live_stop_watching else R.string.live_watch_station)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(if (isWatched) R.drawable.ic_sheet_bell_active else R.drawable.ic_sheet_bell),
                        contentDescription = null,
                        tint = if (isWatched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                },
                onClick = {
                    expanded = false
                    onToggleWatch()
                },
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun StationSheetPreview() {
    BusuTheme {
        StationSheet(
            stationName = "Piața Mihai Viteazu",
            stopId = 1,
            linesFor = { previewLinesFlow },
            isFavorite = true,
            onToggleFavorite = {},
            onArrivalPicked = {},
            onRetry = {},
            onClose = {},
            onBack = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}
