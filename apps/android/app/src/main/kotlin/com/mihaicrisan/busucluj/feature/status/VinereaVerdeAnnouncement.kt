package com.mihaicrisan.busucluj.feature.status

import android.content.Context
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.notifications.FridayTrigger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant

/**
 * Whether the map's Vinerea Verde pill is up. It shows on the first map visit of each
 * Friday (in service hours), once the live status pill has cleared, and a day stamp
 * keeps later launches that Friday quiet. Twin of iOS `VinereaVerdeAnnouncement`.
 */
object VinereaVerdeAnnouncement {
    private const val PREFS = "busu.vinereaVerde"
    private const val LAST_SHOWN_KEY = "lastShown"

    private val _isShowing = MutableStateFlow(false)
    val isShowing: StateFlow<Boolean> = _isShowing.asStateFlow()

    /** Settings → Developer asked for it, whatever the day or stamp. */
    private val _isRequested = MutableStateFlow(false)
    val isRequested: StateFlow<Boolean> = _isRequested.asStateFlow()

    fun update(context: Context, now: Instant, status: LiveStatus, isMapVisible: Boolean) {
        if (!isMapVisible || _isShowing.value) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (_isRequested.value) {
            _isRequested.value = false
            _isShowing.value = true
        } else if (status == LiveStatus.RUNNING && FridayTrigger.shouldAnnounce(now, prefs.getString(LAST_SHOWN_KEY, null))) {
            prefs.edit().putString(LAST_SHOWN_KEY, FridayTrigger.dayStamp(now)).apply()
            _isShowing.value = true
        }
    }

    fun dismiss() {
        _isShowing.value = false
    }

    fun requestPreview() {
        _isRequested.value = true
    }
}
