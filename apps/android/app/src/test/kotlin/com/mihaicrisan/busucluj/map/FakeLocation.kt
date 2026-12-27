package com.mihaicrisan.busucluj.map

import android.animation.ValueAnimator
import com.mapbox.common.location.LocationError
import com.mapbox.geojson.Point
import com.mapbox.maps.plugin.locationcomponent.LocationConsumer
import com.mapbox.maps.plugin.locationcomponent.LocationProvider

/** The phone's location and compass, sent by hand. */
internal class FakePhoneLocation : LocationProvider {
    val listeners = mutableSetOf<LocationConsumer>()

    override fun registerLocationConsumer(locationConsumer: LocationConsumer) {
        listeners += locationConsumer
    }

    override fun unRegisterLocationConsumer(locationConsumer: LocationConsumer) {
        listeners -= locationConsumer
    }

    fun fix(point: Point) = listeners.forEach { it.onLocationUpdated(point, options = null) }

    fun turn(degrees: Double) = listeners.forEach { it.onBearingUpdated(degrees, options = null) }

    fun accuracy(meters: Double) = listeners.forEach { it.onHorizontalAccuracyRadiusUpdated(meters, options = null) }
}

/** The map's side: what the dot was told to do. */
internal class FakeDot : LocationConsumer {
    val places = mutableListOf<Point>()
    val bearings = mutableListOf<Double>()
    val accuracies = mutableListOf<Double>()

    /** For each place, whether the dot was put there by an animation of its own rather than Mapbox's one-second glide. */
    val jumped = mutableListOf<Boolean>()

    override fun onLocationUpdated(vararg location: Point, options: (ValueAnimator.() -> Unit)?) {
        places += location.last()
        jumped += options != null
    }

    override fun onBearingUpdated(vararg bearing: Double, options: (ValueAnimator.() -> Unit)?) {
        bearings += bearing.last()
    }

    override fun onHorizontalAccuracyRadiusUpdated(vararg radius: Double, options: (ValueAnimator.() -> Unit)?) {
        accuracies += radius.last()
    }

    override fun onError(error: LocationError) = Unit
    override fun onPuckAccuracyRadiusAnimatorDefaultOptionsUpdated(options: ValueAnimator.() -> Unit) = Unit
    override fun onPuckBearingAnimatorDefaultOptionsUpdated(options: ValueAnimator.() -> Unit) = Unit
    override fun onPuckLocationAnimatorDefaultOptionsUpdated(options: ValueAnimator.() -> Unit) = Unit
}
