package com.mihaicrisan.busucluj

import android.content.Context
import com.mihaicrisan.busucluj.data.AppGate
import com.mihaicrisan.busucluj.data.NetworkMonitor
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.convex.ConvexService
import com.mihaicrisan.busucluj.data.local.BusuDatabase
import com.mihaicrisan.busucluj.data.local.SyncManager
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.devtools.E2EFixtures
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * App-wide singletons, created once by [BusuApplication]. An E2E fixture launch
 * gets the bundled backend, a network that is always up and no `status.json`.
 */
class AppGraph(context: Context) {
    val convex = E2EFixtures.convexClient(context)?.let { ConvexService(it) } ?: ConvexService()
    val database = BusuDatabase.create(context)
    val syncManager = SyncManager(
        database.routeDao(),
        database.shapeDao(),
        database.scheduleDao(),
        context.getSharedPreferences("sync", Context.MODE_PRIVATE),
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val hasNetwork = if (E2EFixtures.isOn) MutableStateFlow(true) else NetworkMonitor(context).isUsable
    val repository = TransitDataRepository(convex, syncManager, scope, hasNetwork)
    val appGate = AppGate(
        BuildConfig.VERSION_NAME,
        DebugOverrides.state,
        repository.isOffline,
        scope,
        fetchesStatus = !E2EFixtures.isOn,
    )
}
