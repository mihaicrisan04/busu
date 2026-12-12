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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.mihaicrisan.busucluj.design.openUrl
import com.mihaicrisan.busucluj.feature.status.LockScreenAnnouncement
import com.mihaicrisan.busucluj.feature.tips.AppTip
import com.mihaicrisan.busucluj.feature.tips.TipAnchor
import com.mihaicrisan.busucluj.live.LiveWatch
import com.mihaicrisan.busucluj.live.rememberLiveWatchToggle
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * A station's screen: its lines under a pinned header with the station's name,
 * its star and lock screen marks, one "more" menu and the close button. The
 * header is there from the first frame; only the rows wait for data, as
 * skeletons. Its bell shows once the station is on the lock screen, after the
 * map's moment of saying so. In an [AnchoredSheet], [rise] turns the header
 * into the pill at the lowest anchor, and [bottomInset] is the system bar the
 * sheet sits on.
 *
 * Picking an arrival only reports it: the host resolves `arrival.vehicleId`
 * against the live vehicles and falls back to `arrival.routeId` when that bus has
 * just vanished from the feed.
 */
@Composable
fun StationSheet(
    stationName: String,
    stopId: Int,
    /** Null while the stop isn't located yet. */
    googleMapsUrl: String?,
    /** Null while they load. */
    lines: List<StationLine>?,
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
) {
    var scrolled by remember(stopId) { mutableStateOf(false) }
    val compactPx = with(LocalDensity.current) { CompactRise.toPx() }
    val compact by remember(rise, compactPx) { derivedStateOf { rise.rise < compactPx } }
    val live = rememberLiveWatchToggle()
    val watch = LiveWatch.Station(stopId, stationName)
    val isWatched = live.isOn(watch)
    val announced by LockScreenAnnouncement.shown.collectAsStateWithLifecycle(null)
    // the map is saying so for a moment: the mark joins the name, and the tip the menu, once it stops
    val showsWatched = isWatched && !watch.isSameAs(announced)
    Column(modifier = modifier.fillMaxSize()) {
        // the two forms cross over the sheet's own opaque surface, switched by
        // how tall the sheet is right now rather than by the anchor it rests at
        Crossfade(targetState = compact, animationSpec = DS.Motion.fade(), label = "station header") { form ->
            SheetHeader(
                scrolled = scrolled,
                compact = form,
                onBack = onBack,
                onClose = onClose,
                actions = {
                    StationMenu(
                        isFavorite = isFavorite,
                        isWatched = isWatched,
                        // the header fading out keeps no tip
                        showsLockScreenTip = showsWatched && form == compact,
                        needsPlus = live.needsPlus(watch),
                        googleMapsUrl = googleMapsUrl,
                        onToggleFavorite = onToggleFavorite,
                        onToggleWatch = { live.toggle(watch) },
                    )
                },
            ) {
                StationTitle(
                    name = stationName,
                    isFavorite = isFavorite,
                    isWatched = showsWatched,
                    compact = form,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Box(Modifier.weight(1f)) {
            StopArrivalsView(
                stopId = stopId,
                stopName = stationName,
                lines = lines,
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

/**
 * Favourite, the lock screen and Google Maps behind one "more" button; the lock screen wears a Busu+ tag when it [needsPlus].
 * While [showsLockScreenTip], the tip on turning the lock screen off may point at it.
 */
@Composable
private fun StationMenu(
    isFavorite: Boolean,
    isWatched: Boolean,
    showsLockScreenTip: Boolean,
    needsPlus: Boolean,
    googleMapsUrl: String?,
    onToggleFavorite: () -> Unit,
    onToggleWatch: () -> Unit,
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        TipAnchor(AppTip.LOCK_SCREEN, active = showsLockScreenTip && !expanded) {
            CircleButton(onClick = { expanded = true }, contentDescription = stringResource(R.string.sheet_more)) {
                Icon(
                    painter = painterResource(R.drawable.ic_sheet_more),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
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
            BellMenuItem(
                text = stringResource(if (isWatched) R.string.live_stop_watching else R.string.live_watch_station),
                isOn = isWatched,
                needsPlus = needsPlus,
                iconTint = if (isWatched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = {
                    expanded = false
                    onToggleWatch()
                },
            )
            if (googleMapsUrl != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sheet_open_in_google_maps)) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_sheet_map),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = {
                        expanded = false
                        context.openUrl(googleMapsUrl)
                    },
                )
            }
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
            googleMapsUrl = null,
            lines = previewLines,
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
