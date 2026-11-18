package com.mihaicrisan.busucluj.feature.map.sheet

import android.app.Activity
import android.content.pm.ActivityInfo
import android.provider.Settings
import android.view.OrientationEventListener
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.Nunito
import com.mihaicrisan.busucluj.design.lineNumberStyle
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.station.stationTime
import kotlinx.coroutines.flow.Flow

/**
 * Shows [board] full screen while the phone is held sideways, in an app that's
 * otherwise portrait-only: landscape unlocks with the board and locks again as it
 * leaves. The system's auto-rotate setting still wins. Backing out of the board
 * while sideways keeps it away until the phone is upright again.
 */
@Composable
internal fun SidewaysBoard(board: @Composable () -> Unit) {
    val activity = LocalActivity.current ?: return
    var shown by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf(true) }
    DisposableEffect(activity) {
        val listener = object : OrientationEventListener(activity) {
            override fun onOrientationChanged(degrees: Int) {
                if (degrees == ORIENTATION_UNKNOWN) return
                val sideways = degrees in 60..120 || degrees in 240..300
                val upright = degrees <= 30 || degrees >= 330
                if (sideways && armed && !shown && activity.autoRotates()) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    shown = true
                } else if (upright) {
                    armed = true
                    if (shown) {
                        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        shown = false
                    }
                }
            }
        }
        listener.enable()
        onDispose {
            listener.disable()
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    if (shown) {
        Dialog(
            onDismissRequest = {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                shown = false
                armed = false
            },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            HideSystemBars()
            board()
        }
    }
}

private fun Activity.autoRotates(): Boolean =
    Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1

@Composable
private fun HideSystemBars() {
    val view = LocalView.current
    LaunchedEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

/**
 * A station's lines as a departure board, for a phone turned sideways: the
 * station and the clock on top, then one row per line+direction in the sheet's
 * order (starred lines first) with minutes to the next bus ("~22:58" once its
 * position ages), or the scheduled clock time when none is out. Always dark, big
 * rounded type, nothing else. Keeps its own subscription, re-merged every minute.
 * Twin of iOS `StationBoard`.
 */
@Composable
internal fun StationBoard(title: String, stopId: Int, linesFor: (Int) -> Flow<List<StationLine>?>) {
    // the lines keep the app's purples; only the board itself goes dark
    val lineColors = Busu.colors
    val source by rememberUpdatedState(linesFor)
    val lines by produceState(emptyList<StationLine>(), stopId) {
        source(stopId).collect { value = it.orEmpty() }
    }
    val minute = rememberMinuteOfDay()
    BusuTheme(darkTheme = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Busu.colors.screen)
                .padding(horizontal = DS.Space.xl)
                .padding(top = DS.Space.l),
            verticalArrangement = Arrangement.spacedBy(DS.Space.xl),
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(DS.Space.xl)) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = BoardHeader,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                RollingText("%02d:%02d".format(minute / 60, minute % 60)) {
                    Text(text = it, style = BoardHeader, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(DS.Space.l)) {
                items(lines, key = { it.tripId }) { line ->
                    BoardRow(line, lineColors.forLine(transitModeOf(line.routeType), line.routeShortName), Modifier.animateItem())
                }
            }
        }
    }
}

@Composable
private fun BoardRow(line: StationLine, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DS.Space.xl),
    ) {
        Text(
            text = line.routeShortName,
            modifier = Modifier.width(BoardRowNumberWidth),
            style = lineNumberStyle(BoardRowSize),
            color = color,
            maxLines = 1,
        )
        Text(
            text = line.headsign,
            modifier = Modifier.weight(1f),
            style = BoardRowStyle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val time = line.time
        if (line.arrival != null) {
            val text = when {
                time !is StationTimes.Time.Minutes -> LocalResources.current.stationTime(time)
                time.minutes <= 0 -> stringResource(R.string.sheet_now)
                else -> "${time.minutes}′"
            }
            RollingText(text) {
                Text(text = it, style = BoardRowStyle.copy(fontWeight = FontWeight.ExtraBold), color = MaterialTheme.colorScheme.onSurface)
            }
        } else {
            Text(text = LocalResources.current.stationTime(time), style = BoardRowStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val BoardRowSize = 40.sp
private val BoardRowNumberWidth = 100.dp
private val BoardHeader = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 30.sp, fontFeatureSettings = "tnum")
private val BoardRowStyle = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.SemiBold, fontSize = BoardRowSize, fontFeatureSettings = "tnum")
