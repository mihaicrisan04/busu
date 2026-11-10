package com.mihaicrisan.busucluj.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/**
 * Whether the app is blocked by an update-required or maintenance screen, read
 * from `status.json` on every start (launch and return to the foreground), when
 * the live status turns offline, and every minute while maintenance is up. An
 * unreachable or unreadable file never blocks the app. Twin of iOS `AppGate`.
 * With [fetchesStatus] off the file is never read (E2E fixture runs).
 */
class AppGate(
    private val appVersion: String,
    private val overrides: StateFlow<StateOverride>,
    isOffline: StateFlow<Boolean>,
    private val scope: CoroutineScope,
    private val fetchesStatus: Boolean = true,
) {
    private val fetched = MutableStateFlow<AppGateScreen?>(null)
    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    val screen: StateFlow<AppGateScreen?> = combine(overrides, fetched) { override, fetched ->
        override.appGate?.screen() ?: fetched
    }.stateIn(scope, SharingStarted.Eagerly, null)

    private var pollJob: Job? = null

    init {
        scope.launch { isOffline.filter { it }.collect { refresh() } }
    }

    /** Checks now and polls while maintenance is up, until [stop]. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun start() {
        check()
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            fetched.map { it is AppGateScreen.Maintenance }.distinctUntilChanged().collectLatest { inMaintenance ->
                while (inMaintenance) {
                    delay(MAINTENANCE_POLL_MS)
                    refresh()
                }
            }
        }
    }

    fun stop() {
        pollJob?.cancel()
    }

    fun check() {
        scope.launch { refresh() }
    }

    private suspend fun refresh() {
        if (!fetchesStatus) return
        if (!_isChecking.compareAndSet(expect = false, update = true)) return
        try {
            val body = withContext(Dispatchers.IO) { fetch(statusUrl()) }
            // a blip mid-maintenance keeps the screen up; anywhere else, fail open
            if (body == null && fetched.value is AppGateScreen.Maintenance) return
            fetched.value = body?.let { AppStatus.screen(it, appVersion, Instant.now()) }
        } finally {
            _isChecking.value = false
        }
    }

    private fun statusUrl(): String = overrides.value.statusUrl.trim().ifEmpty { STATUS_URL }

    private fun fetch(url: String): String? = runCatching {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.useCaches = false
        try {
            if (connection.responseCode == HttpURLConnection.HTTP_OK) connection.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    companion object {
        const val STATUS_URL = "https://busu-cluj.app/status.json"
        const val STORE_URL = "https://play.google.com/store/apps/details?id=com.mihaicrisan.busucluj"
        private const val MAINTENANCE_POLL_MS = 60_000L
        private const val TIMEOUT_MS = 10_000
    }
}
