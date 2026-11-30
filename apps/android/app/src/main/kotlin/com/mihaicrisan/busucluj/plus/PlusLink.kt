package com.mihaicrisan.busucluj.plus

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.mihaicrisan.busucluj.BuildConfig
import com.mihaicrisan.busucluj.MainActivity
import com.mihaicrisan.busucluj.live.LiveWatch

/** What Busu+ adds, one paywall slide each, in order; [key] names it in `busu://plus?page=`. */
enum class PlusSlide(val key: String) {
    STATION("station"),
    WIDGETS("widgets"),
    LOCK_SCREEN("lockscreen"),
    LIVE("live"),
    ICONS("icons"),
    ;

    companion object {
        /** The slide a link's `page` names: Your station when it names none, or one this version doesn't know. */
        fun of(key: String?): PlusSlide = entries.firstOrNull { it.key == key } ?: STATION
    }
}

/**
 * `busu://plus` (`busu-dev://plus` on debug builds): the paywall, opened from
 * a locked widget (`?from=widget`) or the ended live notification (`?from=live`),
 * on the slide that explains what was tapped (`&page=lockscreen`).
 */
data class PlusLink(val trigger: PaywallTrigger, val slide: PlusSlide = PlusSlide.STATION) {
    /** Tapped on a locked widget or the notification that ended with the gift. */
    val isFromLockedSurface: Boolean get() = trigger in sources

    val uri: Uri
        get() = Uri.Builder()
            .scheme(BuildConfig.DEEP_LINK_SCHEME)
            .authority(HOST)
            .appendQueryParameter(FROM, trigger.value)
            .appendQueryParameter(PAGE, slide.key)
            .build()

    /** Opens the app on the paywall, reusing the running app rather than stacking a second one. */
    fun intent(context: Context): Intent = Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_VIEW)
        .setData(uri)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    companion object {
        /** Following a bus after the gift: the paywall on its lock screen slide. */
        val FOLLOW = PlusLink(PaywallTrigger.LIVE, PlusSlide.LOCK_SCREEN)

        /** Watching a station after the gift: the paywall on its live notification slide. */
        val STATION_WATCH = PlusLink(PaywallTrigger.LIVE, PlusSlide.LIVE)

        private const val HOST = "plus"
        private const val FROM = "from"
        private const val PAGE = "page"

        /** Where a link may say it came from; anything else is a plain deep link. */
        private val sources = listOf(PaywallTrigger.WIDGET, PaywallTrigger.LIVE)

        /** The way into [watch] while it's locked. */
        fun live(watch: LiveWatch): PlusLink = if (watch is LiveWatch.Bus) FOLLOW else STATION_WATCH

        fun parse(link: Uri?): PlusLink? {
            if (link?.scheme != BuildConfig.DEEP_LINK_SCHEME || link.host != HOST) return null
            return of(from = link.getQueryParameter(FROM), page = link.getQueryParameter(PAGE))
        }

        /** A link's `from` and `page` query values, read the way [parse] reads them. */
        internal fun of(from: String?, page: String?) = PlusLink(
            trigger = sources.firstOrNull { it.value == from } ?: PaywallTrigger.DEEP_LINK,
            slide = PlusSlide.of(page),
        )
    }
}
