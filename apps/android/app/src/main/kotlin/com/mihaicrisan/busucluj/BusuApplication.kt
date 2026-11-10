package com.mihaicrisan.busucluj

import android.app.Application
import com.mapbox.common.MapboxOptions
import com.mapbox.maps.module.telemetry.MapTelemetryImpl
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewStore
import com.mihaicrisan.busucluj.notifications.NotificationService
import com.mihaicrisan.busucluj.telemetry.Telemetry

class BusuApplication : Application() {
    /** Built on first use, after [MainActivity] has read its launch intent. */
    val graph: AppGraph by lazy { AppGraph(this) }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.MAPBOX_ACCESS_TOKEN.isNotBlank()) {
            MapboxOptions.accessToken = BuildConfig.MAPBOX_ACCESS_TOKEN
        }
        // before any map exists, so not even the first map load on a fresh install reports to Mapbox
        MapTelemetryImpl(this).setUserTelemetryRequestState(false)
        Telemetry.start(this)
        DebugOverrides.install(this)
        WhatsNewStore.install(this)
        NotificationService.resync(this)
    }
}
