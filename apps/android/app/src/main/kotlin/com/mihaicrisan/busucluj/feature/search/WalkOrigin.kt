package com.mihaicrisan.busucluj.feature.search

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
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
import kotlinx.coroutines.flow.filter

/**
 * Keeps [origin], where walks count from, on the phone's fix in Cluj while the
 * screen shows, only when location is already allowed and on: it never asks,
 * and it clears when location is off. It moves on only every [MOVE_METERS] so
 * the lists don't reshuffle on every fix.
 */
@Composable
internal fun FollowWalkOrigin(origin: MutableState<Coordinate?>) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(context, lifecycle, origin) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val fixes = context.locationFixes()
            if (fixes == null) {
                origin.value = null
                return@repeatOnLifecycle
            }
            fixes.filter(::isInCluj).collect { fix ->
                if (origin.value?.let { Walk.between(it, fix).meters > MOVE_METERS } != false) origin.value = fix
            }
        }
    }
}

/**
 * The last known fix, then new ones; null without the permission or with
 * location off. The providers listed are only the ones the permission covers.
 */
@SuppressLint("MissingPermission")
private fun Context.locationFixes(): Flow<Coordinate>? {
    val manager = getSystemService(LocationManager::class.java)
    if (manager == null || !hasLocationPermission() || !LocationManagerCompat.isLocationEnabled(manager)) return null
    val providers = manager.getProviders(true)
    val provider = PreferredProviders.firstOrNull { it in providers } ?: providers.firstOrNull() ?: return null
    return callbackFlow {
        providers.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }?.let { trySend(it.coordinate) }
        val listener = LocationListenerCompat { trySend(it.coordinate) }
        // high accuracy, as the map asks: walks are a few hundred metres, and balanced
        // never wakes GPS where network location is off, so no fix would come at all
        val request = LocationRequestCompat.Builder(UPDATE_INTERVAL_MS)
            .setMinUpdateDistanceMeters(MOVE_METERS.toFloat())
            .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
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
