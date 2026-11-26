package com.mihaicrisan.busucluj.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProduceStateScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import com.mihaicrisan.busucluj.BusuApplication
import com.mihaicrisan.busucluj.R
import java.time.Instant
import kotlin.reflect.KClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Every home-screen widget the app offers, in the order the Settings gallery shows them. */
enum class BusuWidget(
    val receiver: KClass<out GlanceAppWidgetReceiver>,
    val widget: BusuGlanceWidget,
    @param:StringRes val title: Int,
    @param:StringRes val sizes: Int,
    /** Its size on a 6.1" phone, for the Settings gallery like iOS's. */
    val previewSize: DpSize,
) {
    TERMINAL(
        TerminalWidgetReceiver::class,
        TerminalWidget(),
        R.string.widget_terminal_title,
        R.string.widgets_sizes_small,
        DpSize(158.dp, 158.dp),
    ),
    LINE(
        LineWidgetReceiver::class,
        LineWidget(),
        R.string.widgets_line_gallery_title,
        R.string.widgets_sizes_medium_large,
        MediumSize,
    ),
    TWO_LINES(
        TwoLinesWidgetReceiver::class,
        TwoLinesWidget(),
        R.string.widget_two_lines_title,
        R.string.widgets_sizes_medium_large,
        MediumSize,
    ),
    FOUR_LINES(
        FourLinesWidgetReceiver::class,
        FourLinesWidget(),
        R.string.widget_four_lines_title,
        R.string.widgets_sizes_large,
        DpSize(338.dp, 354.dp),
    ),
    STATION(
        StationWidgetReceiver::class,
        StationWidget(),
        R.string.widget_station_title,
        R.string.widgets_sizes_medium_large,
        MediumSize,
    ),
    ;

    companion object {
        /** The kind of a placed widget, null when [appWidgetId] isn't one of ours. */
        fun of(context: Context, appWidgetId: Int): BusuWidget? {
            val provider = AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId)?.provider ?: return null
            return entries.firstOrNull { it.receiver.java.name == provider.className }
        }
    }
}

private val MediumSize = DpSize(338.dp, 158.dp)

/**
 * What every widget kind adds to Glance: when its placed widgets next change,
 * for [WidgetClock], and how it looks with your lines, for the Settings gallery
 * and the widget picker.
 */
abstract class BusuGlanceWidget : GlanceAppWidget() {
    /**
     * Exact rather than responsive buckets: a 4×4 runs from about 250 to 400dp
     * tall across launchers, and a board fills whatever height it gets with rows.
     */
    override val sizeMode = SizeMode.Exact

    /** The board a timetable widget shows; null for the station widget. */
    open val boardKind: BoardKind? get() = null

    /** The next moment any placed widget of this kind changes; null when none is placed. */
    abstract suspend fun nextChange(context: Context, now: Instant): Instant?

    /** The widget drawn from [timetable] where it can be, else from samples. */
    @Composable
    abstract fun Preview(timetable: WidgetTimetable?)

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideContent { Preview(null) }
    }
}

object BusuWidgets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Bumped on every redraw. Glance reads a widget's data when it opens a
     * session; a redraw that arrives while one is still open only recomposes, so
     * the content reloads on this ([rememberWidgetData]).
     */
    internal val revision = MutableStateFlow(0)

    /** Redraws every placed widget and re-arms [WidgetClock]: after new timetables, favorites or settings. */
    suspend fun updateAll(context: Context) {
        revision.update { it + 1 }
        BusuWidget.entries.forEach { it.widget.updateAll(context) }
        WidgetClock.rearm(context)
    }

    fun rearmLater(context: Context) {
        val app = context.applicationContext
        scope.launch { WidgetClock.rearm(app) }
    }

    /** One widget, after its setup screen saved a pick. */
    suspend fun update(context: Context, appWidgetId: Int) {
        val widget = BusuWidget.of(context, appWidgetId) ?: return
        revision.update { it + 1 }
        widget.widget.update(context, GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId))
        WidgetClock.rearm(context)
    }

    /**
     * The widget picker's previews on Android 15+, drawn with sample lines. The
     * system rate-limits the call, so it runs once per app version.
     */
    fun publishPreviews(context: Context, versionCode: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val prefs = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)
        if (prefs.getInt("previewsVersion", 0) == versionCode) return
        val app = context.applicationContext
        scope.launch {
            val manager = GlanceAppWidgetManager(app)
            val published = BusuWidget.entries.all {
                manager.setWidgetPreviews(it.receiver) == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS
            }
            if (published) prefs.edit { putInt("previewsVersion", versionCode) }
        }
    }
}

/**
 * A widget's data: [initial] from opening the session, then [produce] on the
 * session's first draw ([justOpened]) and again on every redraw while it stays open.
 */
// [produce] is what assigns the value
@Suppress("ProduceStateDoesNotAssignValue")
@Composable
internal fun <T> rememberWidgetData(initial: T, produce: suspend ProduceStateScope<T>.(justOpened: Boolean) -> Unit): T {
    val revision by BusuWidgets.revision.collectAsState()
    val opened = remember { revision }
    return produceState(initial, revision) { produce(revision == opened) }.value
}

val Context.widgetTimetables: WidgetTimetables
    get() = (applicationContext as BusuApplication).graph.widgetTimetables

/** After the Busu+ gift, widgets are Busu+ only: someone without it sees [LockedWidget]. */
internal suspend fun Context.isWidgetLocked(): Boolean =
    !(applicationContext as BusuApplication).graph.plus.isEntitled()

/**
 * Glance's receiver, plus the clock: a widget added, resized or removed changes
 * when the next redraw is due. (Glance holds the broadcast open itself, so the
 * re-arm runs on the app's scope.)
 */
abstract class BusuWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        BusuWidgets.rearmLater(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetConfigStore(context).remove(appWidgetIds)
        BusuWidgets.rearmLater(context)
    }
}

class TerminalWidgetReceiver : BusuWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget get() = BusuWidget.TERMINAL.widget
}

class LineWidgetReceiver : BusuWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget get() = BusuWidget.LINE.widget
}

class TwoLinesWidgetReceiver : BusuWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget get() = BusuWidget.TWO_LINES.widget
}

class FourLinesWidgetReceiver : BusuWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget get() = BusuWidget.FOUR_LINES.widget
}

class StationWidgetReceiver : BusuWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget get() = BusuWidget.STATION.widget
}

/** Runs a suspending block off the main thread for the length a broadcast may take. */
internal fun BroadcastReceiver.launchAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.Default).launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}
