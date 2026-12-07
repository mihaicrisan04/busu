package com.mihaicrisan.busucluj

import android.app.Application
import com.mapbox.common.MapboxOptions
import com.mapbox.maps.module.telemetry.MapTelemetryImpl
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.feature.tips.TipStore
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewStore
import com.mihaicrisan.busucluj.live.LiveNotification
import com.mihaicrisan.busucluj.notifications.NotificationService
import com.mihaicrisan.busucluj.plus.PaywallHistoryStore
import com.mihaicrisan.busucluj.telemetry.Telemetry
import com.mihaicrisan.busucluj.widget.BusuWidgets

class BusuApplication : Application() {
    lateinit var graph: AppGraph
        private set

    /** False until [MainActivity] first starts in this process, so a return after process death still counts as an open. */
    var hasMainActivityStarted = false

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
        PaywallHistoryStore.install(this)
        TipStore.install(this)
        graph = AppGraph(this)
        NotificationService.resync(this)
        LiveNotification.createChannel(this)
        BusuWidgets.publishPreviews(this, BuildConfig.VERSION_CODE)
    }
}
