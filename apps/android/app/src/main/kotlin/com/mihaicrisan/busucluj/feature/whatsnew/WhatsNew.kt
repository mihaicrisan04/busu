package com.mihaicrisan.busucluj.feature.whatsnew

import com.mihaicrisan.busucluj.data.SemanticVersion
import com.mihaicrisan.busucluj.plus.PlusAccess
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The What's New feed bundled as `assets/whats-new.json`, generated from every
 * `releases/x.y.0.yml` that has `highlights` (`bun scripts/whats-new.ts`, BUSU-25).
 * Ids stay strings so a feed naming one this build doesn't know still decodes;
 * [Item.resolved] drops what it can't draw. Twin of iOS `WhatsNewFeed`.
 */
@Serializable
data class WhatsNewFeed(val releases: List<Release>) {
    @Serializable
    data class Release(val version: String, val platforms: List<String>, val items: List<Item>)

    /** One page of the sheet. */
    @Serializable
    data class Item(
        val icon: String,
        val title: Localized,
        val body: Localized,
        /** A [WhatsNewGraphic] id; items from before 1.3 have none and show their stamped [icon]. */
        val graphic: String? = null,
        val tab: Localized? = null,
        val chip: String? = null,
        val action: String? = null,
        /** The wording once the gift is over, and the action for someone who bought nothing. */
        val afterGift: AfterGift? = null,
        /** Android's wording where the platforms differ. */
        val android: Android? = null,
    ) {
        /**
         * The page for [variant]. In the gift: Android's title and body where it has them,
         * the shared ones otherwise. Outside it: Android's after-gift copy, the shared
         * after-gift copy, then the gift's. The gift's chips only show during it. [canSell] false
         * (no store in this build) swaps "See plans" for "Add a widget".
         */
        fun resolved(variant: WhatsNewVariant, canSell: Boolean = true): WhatsNewPage {
            val gift = variant == WhatsNewVariant.GIFT
            val giftCopy = Copy(android?.title ?: title, android?.body ?: body)
            val copy = (if (gift) null else android?.afterGift ?: afterGift?.copy) ?: giftCopy
            val actionId = if (variant == WhatsNewVariant.AFTER_GIFT) afterGift?.action ?: action else action
            val action = WhatsNewAction.of(actionId)
                ?.let { if (it == WhatsNewAction.PAYWALL && !canSell) WhatsNewAction.ADD_WIDGET else it }
            return WhatsNewPage(
                icon = icon,
                graphic = graphic,
                tab = android?.tab ?: tab ?: copy.title,
                title = copy.title,
                body = copy.body,
                chip = if (gift) WhatsNewChip.of(chip) else null,
                action = action,
            )
        }
    }

    @Serializable
    data class Copy(val title: Localized, val body: Localized)

    @Serializable
    data class AfterGift(val title: Localized, val body: Localized, val action: String? = null) {
        val copy get() = Copy(title, body)
    }

    @Serializable
    data class Android(
        val title: Localized? = null,
        val body: Localized? = null,
        val tab: Localized? = null,
        val afterGift: Copy? = null,
    )

    @Serializable
    data class Localized(val ro: String, val en: String) {
        fun text(language: String) = if (language == "ro") ro else en
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Fails closed: a feed that doesn't decode shows nothing. */
        fun decode(text: String): WhatsNewFeed =
            runCatching { json.decodeFromString<WhatsNewFeed>(text) }.getOrDefault(WhatsNewFeed(emptyList()))
    }
}

/** One page as this reader sees it. */
data class WhatsNewPage(
    val icon: String,
    val graphic: String?,
    val tab: WhatsNewFeed.Localized,
    val title: WhatsNewFeed.Localized,
    val body: WhatsNewFeed.Localized,
    val chip: WhatsNewChip?,
    val action: WhatsNewAction?,
) {
    /** The analytics name of what the page shows. */
    val event: String get() = graphic ?: "legacy"
}

/** The title as the description's bold lead: "Busu+ is already on." */
internal fun leadOf(title: String): String = if (title.lastOrNull()?.let { it in ".?!" } == true) title else "$title."

/** The chip over an item's text while the gift runs. Every id in `WHATS_NEW_CHIPS`. */
enum class WhatsNewChip {
    /** "Free until 8 March" */
    GIFT,

    /** "In Busu+, free until 8 March" */
    IN_PLUS,
    ;

    companion object {
        fun of(id: String?): WhatsNewChip? = when (id) {
            "gift" -> GIFT
            "inPlus" -> IN_PLUS
            else -> null
        }
    }
}

/** An item's secondary button. Every id in `WHATS_NEW_ACTIONS`. */
enum class WhatsNewAction(val event: String) {
    ADD_WIDGET("add_widget"),
    FIND_STATION("find_station"),
    PAYWALL("paywall"),
    ;

    companion object {
        fun of(id: String?): WhatsNewAction? = when (id) {
            "addWidget" -> ADD_WIDGET
            "findStation" -> FIND_STATION
            "paywall" -> PAYWALL
            else -> null
        }
    }
}

/** Who's reading, as far as the sheet's copy goes. Resolved when it appears. */
@Serializable
enum class WhatsNewVariant(val event: String) {
    /** Busu+ is on as the launch gift. */
    GIFT("gift"),

    /** The gift is over and nothing was bought. */
    AFTER_GIFT("after_gift"),

    /** A subscription or Lifetime. */
    BOUGHT("bought"),
    ;

    companion object {
        fun of(access: PlusAccess, now: Instant = Instant.now()): WhatsNewVariant = when (access) {
            is PlusAccess.Gift -> if (now < access.until) GIFT else AFTER_GIFT
            PlusAccess.Free -> AFTER_GIFT
            PlusAccess.Lifetime, is PlusAccess.Subscribed -> BOUGHT
        }
    }
}

/** Where a presentation came from, for its analytics. */
enum class WhatsNewSource(val event: String) {
    /** The map, after an update. */
    UPDATE("update"),

    /** Settings → About → What's new, or the developer page. */
    SETTINGS("settings"),
}

/** What one presentation of the sheet shows: the items of one or more releases, newest first, under the newest release. */
data class WhatsNewContent(val version: String, val items: List<WhatsNewFeed.Item>)

/** When the sheet shows and what it holds. Pure, so the rules are unit-tested. */
object WhatsNewRules {
    const val PLATFORM = "android"

    /** Every release this platform shipped after [lastSeen], up to [current], merged newest first and capped. */
    fun unseen(feed: WhatsNewFeed, lastSeen: SemanticVersion, current: SemanticVersion, cap: Int): WhatsNewContent? =
        merge(releases(feed, current).filter { it.first > lastSeen }, cap)

    /** The newest release up to [current], for Settings → What's new. */
    fun latest(feed: WhatsNewFeed, current: SemanticVersion, cap: Int): WhatsNewContent? =
        merge(releases(feed, current).take(1), cap)

    private fun releases(feed: WhatsNewFeed, current: SemanticVersion) = feed.releases
        .filter { PLATFORM in it.platforms && it.items.isNotEmpty() }
        .mapNotNull { release -> SemanticVersion.parse(release.version)?.let { it to release } }
        .filter { it.first <= current }
        .sortedByDescending { it.first }

    private fun merge(releases: List<Pair<SemanticVersion, WhatsNewFeed.Release>>, cap: Int): WhatsNewContent? {
        val newest = releases.firstOrNull()?.second ?: return null
        return WhatsNewContent(
            version = newest.version,
            items = releases.flatMap { it.second.items }.take(cap.coerceAtLeast(1)),
        )
    }
}
