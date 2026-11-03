package com.mihaicrisan.busucluj

import android.content.Context
import com.mihaicrisan.busucluj.data.AppGate
import com.mihaicrisan.busucluj.data.NetworkMonitor
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.convex.ConvexService
import com.mihaicrisan.busucluj.data.local.BusuDatabase
import com.mihaicrisan.busucluj.data.local.SyncManager
import com.mihaicrisan.busucluj.data.prefs.FavoriteStationsStore
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** App-wide singletons, created once in [BusuApplication]. */
class AppGraph(context: Context) {
    val convex = ConvexService()
    val database = BusuDatabase.create(context)
    val syncManager = SyncManager(
        database.routeDao(),
        database.shapeDao(),
        database.scheduleDao(),
        context.getSharedPreferences("sync", Context.MODE_PRIVATE),
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val network = NetworkMonitor(context)
    val repository = TransitDataRepository(convex, syncManager, scope, network.isUsable)
    val favoriteStations = FavoriteStationsStore(context)
    val appGate = AppGate(BuildConfig.VERSION_NAME, DebugOverrides.state, repository.isOffline, scope)
}
