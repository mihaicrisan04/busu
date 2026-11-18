package com.mihaicrisan.busucluj.feature.search

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.model.Coordinate
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A station on foot from the phone: the straight-line distance at a walking
 * pace of about 80 m a minute, rounded up. Twin of iOS `Walk`.
 */
@Immutable
data class Walk(val meters: Double) {
    val minutes: Int get() = maxOf(ceil(meters / METERS_PER_MINUTE).toInt(), 1)

    /** A kilometre and more is a ride away: it shows as a distance, not a walk. */
    val isWalk: Boolean get() = meters < 1_000

    /** The distance as shown on foot, to the nearest 10 m. */
    val roundedMeters: Int get() = (meters / 10).roundToInt() * 10

    companion object {
        private const val METERS_PER_MINUTE = 80.0
        private const val EARTH_RADIUS_METERS = 6_371_000.0

        /** Great-circle distance, well within a metre of the platform's at city scale. */
        fun between(from: Coordinate, to: Coordinate): Walk {
            val dLat = Math.toRadians(to.latitude - from.latitude)
            val dLon = Math.toRadians(to.longitude - from.longitude)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(from.latitude)) * cos(Math.toRadians(to.latitude)) * sin(dLon / 2).pow(2)
            return Walk(2 * EARTH_RADIUS_METERS * asin(sqrt(a)))
        }
    }
}

/** The longest first, for the room there is: "2 min walk · 140 m", then "2 min walk"; past a kilometre "1.2 km". */
@Composable
internal fun Walk.descriptions(): List<String> {
    val walk = stringResource(R.string.search_walk_minutes, minutes)
    return if (isWalk) listOf("$walk · ${distance()}", walk) else listOf(distance())
}

/** The shortest form, beside a station's destinations: "2 min walk", or "1.2 km". */
@Composable
internal fun Walk.short(): String = descriptions().last()

@Composable
private fun Walk.distance(): String {
    val format = MeasureFormat.getInstance(LocalConfiguration.current.locales[0], MeasureFormat.FormatWidth.SHORT)
    return if (isWalk) {
        format.format(Measure(roundedMeters, MeasureUnit.METER))
    } else {
        format.format(Measure((meters / 100).roundToInt() / 10.0, MeasureUnit.KILOMETER))
    }
}
