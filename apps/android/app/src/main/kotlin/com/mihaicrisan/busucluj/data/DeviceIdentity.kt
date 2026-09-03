package com.mihaicrisan.busucluj.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.deviceStore by preferencesDataStore(name = "device_identity")
private val DEVICE_ID = stringPreferencesKey("deviceId")

/**
 * Stable per-install identifier — the anonymous key for backend-synced user data
 * (preferences today, favourites once they move to Convex) until Clerk auth
 * lands. Generated once on first read and never changes.
 */
class DeviceIdentity(private val context: Context) {
    private val mutex = Mutex()

    @Volatile
    private var cached: String? = null

    suspend fun current(): String = cached ?: mutex.withLock {
        cached ?: context.deviceStore
            .edit { prefs -> prefs[DEVICE_ID] = prefs[DEVICE_ID] ?: UUID.randomUUID().toString() }
            .let { it[DEVICE_ID]!! }
            .also { cached = it }
    }
}
