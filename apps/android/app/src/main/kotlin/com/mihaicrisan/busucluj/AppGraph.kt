package com.mihaicrisan.busucluj

import android.content.Context
import com.mihaicrisan.busucluj.data.AppGate
import com.mihaicrisan.busucluj.data.NetworkMonitor
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.VehicleFeed
import com.mihaicrisan.busucluj.data.convex.ConvexService
import com.mihaicrisan.busucluj.data.local.BusuDatabase
import com.mihaicrisan.busucluj.data.local.LineCache
import com.mihaicrisan.busucluj.data.local.SyncManager
import com.mihaicrisan.busucluj.data.prefs.FavoriteStationsStore
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.devtools.PlusDebug
import com.mihaicrisan.busucluj.feature.tips.TipStore
import com.mihaicrisan.busucluj.plus.AppIconStore
import com.mihaicrisan.busucluj.plus.PlusPaywallPresenter
import com.mihaicrisan.busucluj.plus.PlusStore
import com.mihaicrisan.busucluj.telemetry.TransportWatch
import com.mihaicrisan.busucluj.widget.BusuWidgets
import com.mihaicrisan.busucluj.widget.WidgetTimetables
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch

/** App-wide singletons, created once in [BusuApplication]. */
class AppGraph(context: Context) {
    private val network = NetworkMonitor(context)
    val convex = ConvexService(network.isValidated)
    val database = BusuDatabase.create(context)
    private val syncPrefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    val syncManager = SyncManager(
        database.routeDao(),
        database.stopDao(),
        database.shapeDao(),
        database.scheduleDao(),
        syncPrefs,
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val repository = TransitDataRepository(
        convex,
        syncManager,
        LineCache(File(context.cacheDir, "lines-v1")),
        scope,
        network.isUsable,
        VehicleFeed(convex, syncPrefs),
        starredRouteIds = database.favoriteRouteDao().observeAll()
            .map { routes -> routes.mapTo(mutableSetOf()) { it.routeId } }
            .shareIn(scope, SharingStarted.WhileSubscribed(), replay = 1),
    )
    val favoriteStations = FavoriteStationsStore(context)
    val widgetTimetables = WidgetTimetables(repository, syncManager, database.favoriteRouteDao(), scope, redraw = {
        BusuWidgets.updateAll(context)
    })
    val appGate = AppGate(BuildConfig.VERSION_NAME, DebugOverrides.state, repository.isOffline, scope)
    val plus = PlusStore(context, scope)

    // on the main thread, like the screens that read the paywall's state
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val appIcons = AppIconStore(context, plus::confirmedAccess)
    val paywall = PlusPaywallPresenter(PlusDebug.purchases(plus), mainScope, isAvailable = plus.isEnabled || BuildConfig.DEBUG)

    init {
        TransportWatch.watch(scope, convex.webSocketState, network.networkInterface)
        // a Busu+ icon goes back to the standard one when its access ends; MainActivity asks again on every start
        mainScope.launch { plus.access.drop(1).collect { appIcons.reconcile() } }
        // widgets lock when the gift ends and unlock on a purchase
        scope.launch {
            plus.entitled.drop(1).collect { BusuWidgets.updateAll(context) }
        }
        scope.launch {
            TipStore.riderAlreadyHas(
                favoriteLines = database.favoriteRouteDao().observeAll().first().isNotEmpty(),
                favoriteStations = favoriteStations.stations.first().isNotEmpty(),
            )
        }
    }
}

/** The app's [AppGraph], from any context (screens without a graph parameter, like onboarding and What's New). */
val Context.appGraph: AppGraph get() = (applicationContext as BusuApplication).graph
