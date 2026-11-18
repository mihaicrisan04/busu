package com.mihaicrisan.busucluj.feature.search

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.map.isInCluj
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter

/**
 * Where walks count from: the phone's fix in Cluj while the screen shows, only
 * when location is already allowed and on. It never asks. It moves on only
 * every [MOVE_METERS] so the lists don't reshuffle on every fix.
 */
@Composable
internal fun rememberWalkOrigin(): Coordinate? {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val origin by produceState<Coordinate?>(null, context, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            context.locationFixes().filter(::isInCluj).collect { fix ->
                if (value?.let { Walk.between(it, fix).meters > MOVE_METERS } != false) value = fix
            }
        }
    }
    return origin
}

/**
 * The last known fix, then new ones. Nothing without the permission or with
 * location off; the providers listed are only the ones the permission covers.
 */
@SuppressLint("MissingPermission")
private fun Context.locationFixes(): Flow<Coordinate> {
    val manager = getSystemService(LocationManager::class.java)
    if (manager == null || !hasLocationPermission() || !LocationManagerCompat.isLocationEnabled(manager)) return emptyFlow()
    val providers = manager.getProviders(true)
    val provider = PreferredProviders.firstOrNull { it in providers } ?: providers.firstOrNull() ?: return emptyFlow()
    return callbackFlow {
        providers.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }?.let { trySend(it.coordinate) }
        val listener = LocationListenerCompat { trySend(it.coordinate) }
        val request = LocationRequestCompat.Builder(UPDATE_INTERVAL_MS)
            .setMinUpdateDistanceMeters(MOVE_METERS.toFloat())
            .setQuality(LocationRequestCompat.QUALITY_BALANCED_POWER_ACCURACY)
            .build()
        LocationManagerCompat.requestLocationUpdates(manager, provider, request, ContextCompat.getMainExecutor(this@locationFixes), listener)
        awaitClose { LocationManagerCompat.removeUpdates(manager, listener) }
    }
}

private fun Context.hasLocationPermission() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    .any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

private val Location.coordinate get() = Coordinate(latitude, longitude)

private val PreferredProviders = buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
    add(LocationManager.NETWORK_PROVIDER)
    add(LocationManager.GPS_PROVIDER)
}

private const val MOVE_METERS = 25.0
private const val UPDATE_INTERVAL_MS = 10_000L
