package com.mihaicrisan.busucluj.map

import android.animation.ValueAnimator
import android.content.Context
import com.mapbox.geojson.Point
import com.mapbox.maps.plugin.PuckBearing
import com.mapbox.maps.plugin.locationcomponent.DefaultLocationProvider
import com.mapbox.maps.plugin.locationcomponent.LocationConsumer
import com.mapbox.maps.plugin.locationcomponent.LocationProvider

/**
 * Feeds the location dot only while it can be seen, since Mapbox redraws the whole map for a second after each
 * update. Until location is allowed the phone isn't asked at all; under a cover the latest place is kept, so the
 * dot is already there when the map comes back.
 */
internal class RiderLocationProvider(private val source: LocationProvider) : LocationProvider {
    private val feeds = mutableMapOf<LocationConsumer, Feed>()

    var isAllowed = false
        set(value) {
            if (field == value) return
            field = value
            feeds.values.forEach(if (value) source::registerLocationConsumer else source::unRegisterLocationConsumer)
        }

    var isMapCovered = false
        set(value) {
            field = value
            if (!value) feeds.values.forEach(Feed::catchUp)
        }

    override fun registerLocationConsumer(locationConsumer: LocationConsumer) {
        val feed = feeds.getOrPut(locationConsumer) { Feed(locationConsumer) }
        if (isAllowed) source.registerLocationConsumer(feed)
    }

    override fun unRegisterLocationConsumer(locationConsumer: LocationConsumer) {
        feeds.remove(locationConsumer)?.let(source::unRegisterLocationConsumer)
    }

    private inner class Feed(private val map: LocationConsumer) : LocationConsumer by map {
        private var missedLocation: Point? = null
        private var missedBearing: Double? = null

        override fun onLocationUpdated(vararg location: Point, options: (ValueAnimator.() -> Unit)?) {
            if (isMapCovered) missedLocation = location.last() else map.onLocationUpdated(*location, options = options)
        }

        override fun onBearingUpdated(vararg bearing: Double, options: (ValueAnimator.() -> Unit)?) {
            // a phone with a broken compass sends NaN, which crashes Mapbox once the map follows the rider
            if (bearing.last().isNaN()) return
            if (isMapCovered) missedBearing = bearing.last() else map.onBearingUpdated(*bearing, options = options)
        }

        override fun onHorizontalAccuracyRadiusUpdated(vararg radius: Double, options: (ValueAnimator.() -> Unit)?) {
            if (!isMapCovered) map.onHorizontalAccuracyRadiusUpdated(*radius, options = options)
        }

        /** Straight to where the rider is now, not gliding there from where they were. */
        fun catchUp() {
            missedLocation?.let { map.onLocationUpdated(it, options = { duration = 0 }) }
            missedBearing?.let { map.onBearingUpdated(it, options = { duration = 0 }) }
            missedLocation = null
            missedBearing = null
        }
    }
}

internal fun RiderLocationProvider(context: Context) =
    RiderLocationProvider(DefaultLocationProvider(context).apply { updatePuckBearing(PuckBearing.HEADING) })
