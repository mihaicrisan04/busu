package com.mihaicrisan.busucluj.feature.settings

import android.appwidget.AppWidgetManager
import android.os.Build
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.DefaultShadowColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.PageDots
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.widget.BusuWidget
import com.mihaicrisan.busucluj.widget.GlancePreview
import com.mihaicrisan.busucluj.widget.WidgetTimetable
import com.mihaicrisan.busucluj.widget.widgetTimetables
import java.time.Instant
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch

/**
 * Settings → Widgets: a gallery of every widget drawn with your own favorites
 * (each one can go straight onto the home screen), the timetables the widgets
 * read offline, and how to add one by hand. Twin of iOS `WidgetSettingsView`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetSettingsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val timetables = context.widgetTimetables
    val scope = rememberCoroutineScope()
    val savedAt by timetables.savedAt.collectAsStateWithLifecycle()
    val timetable by produceState<WidgetTimetable?>(null, savedAt) { value = timetables.load() }
    var refreshing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Busu.colors.screen,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_section_widgets)) },
                navigationIcon = { BackButton(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Busu.colors.screen),
            )
        },
    ) { padding ->
        LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + DS.Space.xl)) {
            item(key = "gallery") { Gallery(timetable) }

            section(R.string.widgets_section_timetables) {
                val saved = savedAt
                if (saved != null && timetable != null) {
                    row {
                        SettingsRow(
                            icon = SettingsIcons.Table,
                            title = stringResource(R.string.widgets_saved_lines),
                            value = timetable?.lines?.size?.toString(),
                        )
                    }
                    row {
                        SettingsRow(
                            icon = SettingsIcons.Clock,
                            title = stringResource(R.string.widgets_updated),
                            value = relativeTime(saved),
                        )
                    }
                } else {
                    row {
                        SettingsRow(
                            icon = SettingsIcons.CloudDownload,
                            title = stringResource(R.string.widgets_not_saved),
                            subtitle = stringResource(R.string.widgets_not_saved_detail),
                        )
                    }
                }
                row {
                    SettingsRow(
                        icon = SettingsIcons.Refresh,
                        title = stringResource(R.string.widgets_update_now),
                        subtitle = if (failed) stringResource(R.string.widgets_update_failed) else null,
                        onClick = if (refreshing) {
                            null
                        } else {
                            {
                                refreshing = true
                                scope.launch {
                                    failed = !timetables.refresh(force = true)
                                    refreshing = false
                                }
                            }
                        },
                        trailingContent = if (refreshing) {
                            { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
                        } else {
                            null
                        },
                    )
                }
            }

            section(R.string.widgets_section_add) {
                row { SettingsRow(icon = SettingsIcons.TouchApp, title = stringResource(R.string.widgets_step_hold)) }
                row { SettingsRow(icon = SettingsIcons.Widgets, title = stringResource(R.string.widgets_step_find)) }
                row { SettingsRow(icon = SettingsIcons.Edit, title = stringResource(R.string.widgets_step_change)) }
            }
        }
    }
}

/**
 * The widget gallery: one widget centred, its neighbours peeking in smaller and
 * faded, snapping one at a time, like the iOS carousel. Android can also put
 * the widget on the home screen from here.
 */
@Composable
private fun Gallery(timetable: WidgetTimetable?) {
    val kinds = BusuWidget.entries
    val pager = rememberPagerState { kinds.size }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canPin = remember { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = DS.Space.m),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.m),
    ) {
        BoxWithConstraints {
            HorizontalPager(
                state = pager,
                contentPadding = PaddingValues(horizontal = ((maxWidth - PageWidth) / 2).coerceAtLeast(0.dp)),
                pageSpacing = DS.Space.m,
                beyondViewportPageCount = kinds.size,
            ) { page ->
                GalleryPage(kinds[page], timetable) { (pager.currentPage - page + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f) }
            }
        }
        PageDots(count = kinds.size, current = pager.currentPage, color = MaterialTheme.colorScheme.onSurface, size = 7.dp, restAlpha = 0.2f)
        if (canPin) {
            TextButton(onClick = {
                val widget = kinds[pager.currentPage]
                scope.launch { GlanceAppWidgetManager(context).requestPinGlanceAppWidget(widget.receiver.java, widget.widget) }
            }) {
                Text(stringResource(R.string.widgets_add_to_home))
            }
        }
        Text(
            text = stringResource(
                if (kinds[pager.currentPage] == BusuWidget.STATION) R.string.widget_station_description else R.string.widgets_gallery_footnote,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = DS.Space.l),
        )
    }
}

/** One page: the widget, its name and sizes, shrinking and fading as it slides off centre. */
@Composable
private fun GalleryPage(widget: BusuWidget, timetable: WidgetTimetable?, offset: () -> Float) {
    val alpha = { lerp(1f, 0.5f, offset()) }
    Column(
        modifier = Modifier.graphicsLayer {
            val scale = lerp(1f, 0.88f, offset())
            scaleX = scale
            scaleY = scale
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.m),
    ) {
        WidgetPreview(widget, timetable, alpha)
        Column(
            modifier = Modifier.graphicsLayer { this.alpha = alpha() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(stringResource(widget.title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = stringResource(widget.sizes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Narrow enough that both neighbours peek in, wide enough to read a medium widget. */
private val PageWidth = 236.dp

/** Every preview sits in the same box so the titles line up across pages. */
private val BoxHeight = 180.dp

private val PreviewElevation = 16.dp

/**
 * One widget kind rendered by the widget's own Glance code at a 6.1" phone's
 * size, then scaled down to fit the page. It fades into the page rather than
 * turning see-through, so its shadow never shows through it or gets cropped.
 */
@Composable
private fun WidgetPreview(widget: BusuWidget, timetable: WidgetTimetable?, alpha: () -> Float) {
    val size = widget.previewSize
    val scale = minOf(1f, PageWidth / size.width, BoxHeight / size.height)
    val page = Busu.colors.screen
    Box(Modifier.size(PageWidth, BoxHeight), contentAlignment = Alignment.Center) {
        GlancePreview(
            size = size,
            key = widget to timetable,
            modifier = Modifier
                .graphicsLayer {
                    val fade = alpha()
                    scaleX = scale
                    scaleY = scale
                    shape = RoundedCornerShape(22.dp)
                    clip = true
                    // shadow colours need API 28; older phones fade the shadow by lowering the widget instead
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        shadowElevation = PreviewElevation.toPx()
                        ambientShadowColor = DefaultShadowColor.copy(alpha = fade)
                        spotShadowColor = ambientShadowColor
                    } else {
                        shadowElevation = PreviewElevation.toPx() * fade
                    }
                }
                .drawWithContent {
                    drawContent()
                    drawRect(page, alpha = 1 - alpha())
                },
        ) { widget.widget.Preview(timetable) }
    }
}

/** "now" under a minute, then "5 minutes ago", like iOS's named relative date. */
@Composable
private fun relativeTime(time: Instant): String {
    val now = System.currentTimeMillis()
    return if (now - time.toEpochMilli() < DateUtils.MINUTE_IN_MILLIS) {
        stringResource(R.string.sheet_now)
    } else {
        DateUtils.getRelativeTimeSpanString(time.toEpochMilli(), now, DateUtils.MINUTE_IN_MILLIS).toString()
    }
}
