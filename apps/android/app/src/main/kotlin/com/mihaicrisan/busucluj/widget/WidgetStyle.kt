package com.mihaicrisan.busucluj.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import com.mihaicrisan.busucluj.MainActivity
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.design.BrandTone
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.TransitPalette
import com.mihaicrisan.busucluj.design.darkScheme
import com.mihaicrisan.busucluj.design.lightScheme
import com.mihaicrisan.busucluj.design.transitMode
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent

/** One colour for the light home screen and one for the dark. */
data class DayNight(val day: Color, val night: Color) {
    /** The one [configuration] is showing, for what can't switch by itself, like a notification's large icon. */
    fun resolve(configuration: Configuration): Color =
        if (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES) night else day
}

/**
 * The widgets wear the app's own neutrals, never Material You: monochrome boards
 * like iOS, with the line purples only on the station widget's line numbers.
 */
object WidgetColors {
    private val light = lightScheme(TransitPalette.PurpleLight)
    private val dark = darkScheme(TransitPalette.PurpleDark, TransitPalette.ink(BrandTone.PURPLE))

    val background = DayNight(light.surface, dark.surface)
    val primary = DayNight(light.onSurface, dark.onSurface)
    val secondary = DayNight(light.onSurfaceVariant, dark.onSurfaceVariant)
    val tertiary = DayNight(light.outline, dark.outline)

    fun line(routeType: Int, shortName: String): DayNight {
        val mode = transitMode(routeType)
        return DayNight(
            TransitPalette.PurpleLight.forLine(mode, shortName),
            TransitPalette.PurpleDark.forLine(mode, shortName),
        )
    }
}

/** The widget's card: the theme surface inside the launcher's corners. */
@Composable
fun WidgetSurface(modifier: GlanceModifier = GlanceModifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ColorProvider(WidgetColors.background.day, WidgetColors.background.night))
            .then(launcherCorners)
            .padding(DS.Space.card),
        content = content,
    )
}

/** The launcher's own widget radius on 12+; Glance can't round a background below that. */
private val launcherCorners: GlanceModifier
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        GlanceModifier.cornerRadius(android.R.dimen.system_app_widget_background_radius)
    } else {
        GlanceModifier
    }

/** Taps open the app, at [station] when there is one, or the widget's setup when it has nothing to show until you pick. */
fun widgetTap(context: Context, appWidgetId: Int, setup: Boolean, station: FavoriteStation? = null): Action = when {
    setup -> actionStartActivity(
        Intent(context, WidgetSetupActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
    )
    station != null -> actionStartActivity(MainActivity.openingStation(context, station.stopId, AnalyticsEvent.StopViewOrigin.Widget))
    else -> actionStartActivity(MainActivity.openingFromWidget(context))
}

/** The room inside [WidgetSurface]'s padding. */
fun DpSize.inset(): DpSize = DpSize(width - DS.Space.card * 2, height - DS.Space.card * 2)
