package com.mihaicrisan.busucluj.feature.whatsnew

import com.mihaicrisan.busucluj.data.SemanticVersion
import com.mihaicrisan.busucluj.plus.PlusAccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The What's New feed bundled as `assets/whats-new.json`, generated from every
 * `releases/x.y.0.yml` that has `highlights` (`bun scripts/whats-new.ts`, BUSU-25).
 * Twin of iOS `WhatsNewFeed`.
 */
@Serializable
data class WhatsNewFeed(val releases: List<Release>) {
    @Serializable
    data class Release(
        val version: String,
        val platforms: List<String>,
        /** A [WhatsNewStamp] id; null or unknown draws the tuned stamp. */
        val hero: String? = null,
        val items: List<Item>,
    )

    /**
     * The feed's other item fields (`graphic`, `tab`, `chip`, `action`) belong
     * to iOS's paged sheet and are skipped until Android follows it.
     */
    @Serializable
    data class Item(
        val icon: String,
        val title: Localized,
        val body: Localized,
        /** Android's wording where the platforms differ. */
        val android: Copy? = null,
        /** The wording once the gift is over, for anyone outside it. */
        val afterGift: Copy? = null,
    ) {
        /** What this reader sees: [afterGift] outside the gift, then [android], then the shared copy. */
        fun copy(access: PlusAccess): Copy = afterGift.takeUnless { access is PlusAccess.Gift } ?: android ?: Copy(title, body)
    }

    @Serializable
    data class Copy(val title: Localized, val body: Localized)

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

/** What one presentation of the sheet shows: the items of one or more releases, newest first, under the newest release. */
data class WhatsNewContent(val version: String, val hero: String?, val items: List<WhatsNewFeed.Item>)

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
            hero = newest.hero,
            items = releases.flatMap { it.second.items }.take(cap.coerceAtLeast(1)),
        )
    }
}
