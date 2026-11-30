package com.mihaicrisan.busucluj.feature.whatsnew

import android.content.Context
import android.content.SharedPreferences
import com.mihaicrisan.busucluj.data.SemanticVersion
import com.mihaicrisan.busucluj.devtools.WhatsNewDebug
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shows the What's New sheet once after an update (BUSU-25). A fresh install
 * starts with this version marked seen; an update shows every release since
 * the last one seen, merged, once the map has settled. The version is marked
 * seen when the sheet comes up, so a kill mid-sheet doesn't bring it back.
 * The sheet reports what it showed through [didShow], [didView] and [didDismiss]. Twin of iOS `WhatsNewStore`.
 */
object WhatsNewStore {
    private const val PREFS = "busu.whatsNew"
    private const val LAST_SEEN_KEY = "lastSeenVersion"

    private var prefs: SharedPreferences? = null
    private var bundled = WhatsNewFeed(emptyList())

    /** Drives the map's sheet. */
    private val _presented = MutableStateFlow<WhatsNewContent?>(null)
    val presented: StateFlow<WhatsNewContent?> = _presented.asStateFlow()

    private val _lastSeen = MutableStateFlow<String?>(null)
    val lastSeen: StateFlow<String?> = _lastSeen.asStateFlow()

    /**
     * Set when a notification tap opened the app: that launch is about the
     * notification, so the sheet waits for the next one.
     */
    var isDeferredThisLaunch = false

    fun install(context: Context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also {
            _lastSeen.value = it.getString(LAST_SEEN_KEY, null)
        }
        bundled = runCatching {
            WhatsNewFeed.decode(context.assets.open("whats-new.json").bufferedReader().use { it.readText() })
        }.getOrDefault(bundled)
    }

    /**
     * Run once onboarding's state is known: someone onboarded before this
     * feature existed has seen nothing yet, a fresh install has nothing to catch up on.
     */
    fun bootstrap(onboarded: Boolean) {
        if (_lastSeen.value != null) return
        setLastSeen(if (onboarded) "0" else SemanticVersion.current.toString())
    }

    fun setLastSeen(version: String) {
        _lastSeen.value = version
        prefs?.edit()?.putString(LAST_SEEN_KEY, version)?.apply()
    }

    /** Marks this version seen, keeping the one seen before it for [didShow]. */
    fun markSeen() {
        val current = SemanticVersion.current.toString()
        if (_lastSeen.value != current) seenBefore = _lastSeen.value
        setLastSeen(current)
    }

    /** What the next settled map would show. */
    val pending: WhatsNewContent?
        get() {
            val seen = _lastSeen.value?.let(SemanticVersion::parse) ?: SemanticVersion.current
            return WhatsNewRules.unseen(feed, seen, SemanticVersion.current, tuning.itemCap)
        }

    /** The newest release's highlights, for Settings → What's new. */
    val latest: WhatsNewContent?
        get() = WhatsNewRules.latest(feed, SemanticVersion.current, tuning.itemCap)

    /** The version seen before the last [markSeen] that changed it, until [didShow] reports it. */
    private var seenBefore: String? = null

    /** The map is settled with nothing on top of it: show what's pending. */
    fun presentPending() {
        if (_presented.value != null || isDeferredThisLaunch) return
        val content = pending ?: return
        markSeen()
        _presented.value = content
    }

    fun dismiss() {
        _presented.value = null
    }

    /** A sheet came up: the map's after an update, or one from Settings. `from` is the version seen before this one, or this one on a re-read. */
    fun didShow(content: WhatsNewContent, variant: WhatsNewVariant) {
        val source = if (content == _presented.value) WhatsNewSource.UPDATE else WhatsNewSource.SETTINGS
        val from = seenBefore ?: _lastSeen.value
        Telemetry.track(AnalyticsEvent.WhatsNewShown(from.orEmpty(), content.version, variant.event, content.items.size, source.event))
        seenBefore = null
    }

    /** An item became current for the first time in a presentation; [index] from 0. */
    fun didView(page: WhatsNewPage, index: Int, version: String, auto: Boolean) {
        Telemetry.track(AnalyticsEvent.WhatsNewItemViewed(version, index + 1, page.event, auto))
    }

    /** A presentation went away, [lastIndex] (from 0) the furthest item it reached; [finished] when "Got it" closed it. */
    fun didDismiss(version: String, lastIndex: Int, finished: Boolean) {
        Telemetry.track(AnalyticsEvent.WhatsNewDismissed(version, lastIndex + 1, finished))
    }

    private val tuning get() = WhatsNewDebug.tuning.value

    private val feed get() = WhatsNewDebug.demoFeed(tuning.demo) ?: bundled
}
