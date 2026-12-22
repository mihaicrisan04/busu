package com.mihaicrisan.busucluj.shots

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.StateOverride
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.devtools.PlusDebug
import com.mihaicrisan.busucluj.feature.map.sheet.RouteSheet
import com.mihaicrisan.busucluj.feature.map.sheet.RouteSheetSelection
import com.mihaicrisan.busucluj.feature.map.sheet.StationSheet
import com.mihaicrisan.busucluj.feature.plus.PlusPaywall
import com.mihaicrisan.busucluj.feature.plus.plusStatus
import com.mihaicrisan.busucluj.feature.search.SearchScreen
import com.mihaicrisan.busucluj.feature.settings.SettingsScreen
import com.mihaicrisan.busucluj.plus.PaywallTrigger
import com.mihaicrisan.busucluj.plus.Plus
import com.mihaicrisan.busucluj.plus.PlusAccess
import com.mihaicrisan.busucluj.plus.PlusOffer
import com.mihaicrisan.busucluj.plus.PlusPaywallModel

/**
 * One picture `mise run android:shots` draws, in light and dark, RO and EN:
 * `<screen>-<state>-<light|dark>-<ro|en>.png`.
 */
class Shot(
    val screen: String,
    val state: String,
    /** A phone's, unless it's taller to show what a phone would have to scroll to. */
    val heightDp: Int = 914,
    val override: StateOverride = StateOverride(),
    val content: @Composable ShotStage.() -> Unit,
) {
    val name get() = "$screen-$state"
}

/**
 * Every picture `mise run android:shots` draws. A new one is another [Shot]
 * here, over data from [ShotData]; `apps/ios` draws the same screens and states.
 */
val shots = listOf(
    Shot("station", "arrivals") { Station(ShotData.arrivals) },
    Shot("station", "empty") { Station(emptyList()) },
    Shot("station", "offline", override = StateOverride(liveStatus = LiveStatus.OFFLINE)) { Station(emptyList()) },
    Shot("line", "timetable") { Line(bus = null) },
    Shot("line", "bus", heightDp = 1300) { Line(ShotData.bus) },
    Shot("search", "lines") { Search("") },
    Shot("search", "results") { Search("2") },
    Shot("search", "nomatch") { Search("99") },
    Shot("settings", "gift", heightDp = 1960) { Settings() },
    Shot("paywall", "plans") { Paywall(PlusAccess.Free) },
    Shot("paywall", "gift", heightDp = 1700) { Paywall(gift) },
)

private val gift = PlusAccess.Gift(Plus.SHIPPING_GIFT_ENDS_AT)

/** The tabs' `Scaffold` in the app: its background, and the text colour whatever sets none of its own falls back to. */
@Composable
private fun InTab(content: @Composable () -> Unit) = Surface(color = MaterialTheme.colorScheme.background, content = content)

@Composable
private fun offers() = PlusOffer.offers(PlusDebug.placeholderProducts(), LocalConfiguration.current.locales[0])

@Composable
private fun Station(lines: List<StationLine>) = InTab {
    StationSheet(
        stationName = ShotData.STATION,
        stopId = 4,
        googleMapsUrl = null,
        lines = lines,
        isFavorite = false,
        onToggleFavorite = {},
        onArrivalPicked = {},
        onRetry = {},
        onClose = {},
    )
}

@Composable
private fun Line(bus: Vehicle?) = InTab {
    RouteSheet(
        selection = RouteSheetSelection(ShotData.line.routeId, ShotData.line.shortName, ShotData.line.routeType),
        bundle = null,
        route = ShotData.line,
        vehicle = bus,
        stopMinutes = ShotData.busMinutes,
        directionStops = ShotData.stops,
        stopRoutes = ShotData.connections,
        schedule = ShotData.schedule,
        isLoading = false,
        isFavorite = true,
        direction = 0,
        onToggleFavorite = {},
        onClose = {},
        onSelectConnectingRoute = {},
        onSelectStop = {},
        onDirectionChange = {},
    )
}

@Composable
private fun ShotStage.Search(query: String) = InTab {
    SearchScreen(
        repository = repository,
        favorites = favorites,
        favoriteStations = favoriteStations,
        onShowLine = {},
        onShowStation = {},
        initialQuery = query,
    )
}

@Composable
private fun Settings() = SettingsScreen(
    onClose = {},
    onReplayOnboarding = {},
    modifier = Modifier.fillMaxSize(),
    plusStatus = plusStatus(gift, offers()),
    plusAccess = gift,
)

@Composable
private fun ShotStage.Paywall(access: PlusAccess) = PlusPaywall(
    access = access,
    offers = offers(),
    model = PlusPaywallModel(NoPurchases, scope, PaywallTrigger.SETTINGS),
    onClose = {},
    onUseGoldIcon = {},
)
