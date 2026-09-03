package com.mihaicrisan.busucluj

import android.app.Application
import com.mapbox.common.MapboxOptions

class BusuApplication : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.MAPBOX_ACCESS_TOKEN.isNotBlank()) {
            MapboxOptions.accessToken = BuildConfig.MAPBOX_ACCESS_TOKEN
        }
        graph = AppGraph(this)
    }
}
