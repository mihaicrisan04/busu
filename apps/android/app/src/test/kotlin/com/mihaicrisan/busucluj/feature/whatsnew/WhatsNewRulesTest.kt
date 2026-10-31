package com.mihaicrisan.busucluj.feature.whatsnew

import com.mihaicrisan.busucluj.data.SemanticVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsNewRulesTest {
    private fun item(name: String) = WhatsNewFeed.Item("new", WhatsNewFeed.Localized(name, name), WhatsNewFeed.Localized(name, name))

    private fun release(version: String, items: List<String>, hero: String? = null, platforms: List<String> = listOf("ios", "android")) =
        WhatsNewFeed.Release(version, platforms, hero, items.map(::item))

    private fun v(text: String) = requireNotNull(SemanticVersion.parse(text)) { text }

    private fun unseen(feed: List<WhatsNewFeed.Release>, lastSeen: String, current: String, cap: Int = 4) =
        WhatsNewRules.unseen(WhatsNewFeed(feed), v(lastSeen), v(current), cap)

    private val WhatsNewContent?.titles get() = this?.items?.map { it.title.en }

    @Test
    fun versionLabels() {
        assertEquals("1.2", WhatsNewTuning.VersionStyle.AUTO.label("1.2.0"))
        assertEquals("2", WhatsNewTuning.VersionStyle.AUTO.label("2.0.0"))
        assertEquals("2.0", WhatsNewTuning.VersionStyle.MAJOR_MINOR.label("2.0.0"))
        assertNull(WhatsNewTuning.VersionStyle.NONE.label("1.2.0"))
    }

    @Test
    fun showsTheUpdateOnce() {
        val feed = listOf(release("1.2.0", listOf("a", "b")))
        assertEquals(2, unseen(feed, lastSeen = "1.1.0", current = "1.2.0")?.items?.size)
        assertNull(unseen(feed, lastSeen = "1.2.0", current = "1.2.0"))
    }

    @Test
    fun patchReleaseWithoutHighlightsShowsNothingNew() {
        assertNull(unseen(listOf(release("1.2.0", listOf("a"))), lastSeen = "1.2.0", current = "1.2.1"))
    }

    @Test
    fun skippedVersionsMergeNewestFirstUnderTheNewestRelease() {
        val content = unseen(listOf(release("1.2.0", listOf("old"), hero = "seal"), release("1.3.0", listOf("new1", "new2"))), "1.1.0", "1.3.0")
        assertEquals("1.3.0", content?.version)
        assertEquals(listOf("new1", "new2", "old"), content.titles)
        assertNull(content?.hero)
    }

    @Test
    fun unknownHeroFallsBackToTheTunedStamp() {
        assertEquals(WhatsNewStamp.SEAL, WhatsNewStamp.of("seal", WhatsNewStamp.BUS))
        assertEquals(WhatsNewStamp.BUS, WhatsNewStamp.of("fireworks-v3", WhatsNewStamp.BUS))
        assertEquals(WhatsNewStamp.TICKET, WhatsNewStamp.of(null, WhatsNewStamp.TICKET))
    }

    @Test
    fun capsTheItems() {
        val feed = listOf(release("1.3.0", listOf("a", "b", "c")), release("1.2.0", listOf("d", "e")))
        assertEquals(4, unseen(feed, lastSeen = "1.0.0", current = "1.3.0")?.items?.size)
    }

    @Test
    fun ignoresFutureReleasesAndOtherPlatforms() {
        val feed = listOf(
            release("1.4.0", listOf("future")),
            release("1.3.0", listOf("ios"), platforms = listOf("ios")),
            release("1.2.0", listOf("android")),
        )
        assertEquals(listOf("android"), unseen(feed, lastSeen = "1.0.0", current = "1.3.0").titles)
    }

    @Test
    fun latestIsTheNewestShippedRelease() {
        val feed = WhatsNewFeed(listOf(release("1.2.0", listOf("old")), release("1.3.0", listOf("new"))))
        assertEquals(listOf("new"), WhatsNewRules.latest(feed, v("1.3.1"), cap = 4).titles)
    }

    @Test
    fun feedDecodesAndFailsClosed() {
        val json = """{"releases":[{"version":"1.2.0","platforms":["android"],"hero":null,"items":[{"icon":"locate","title":{"ro":"a","en":"b"},"body":{"ro":"c","en":"d"}}]}]}"""
        assertEquals("b", WhatsNewFeed.decode(json).releases.first().items.first().title.en)
        assertEquals(WhatsNewFeed(emptyList()), WhatsNewFeed.decode("not json"))
    }
}
