package com.mihaicrisan.busucluj.feature.whatsnew

import com.mihaicrisan.busucluj.data.SemanticVersion
import com.mihaicrisan.busucluj.plus.PlusAccess
import com.mihaicrisan.busucluj.plus.PlusPlan
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsNewRulesTest {
    private fun item(name: String) = WhatsNewFeed.Item("new", WhatsNewFeed.Localized(name, name), WhatsNewFeed.Localized(name, name))

    private fun release(version: String, items: List<String>, platforms: List<String> = listOf("ios", "android")) =
        WhatsNewFeed.Release(version, platforms, items.map(::item))

    private fun v(text: String) = requireNotNull(SemanticVersion.parse(text)) { text }

    private fun unseen(feed: List<WhatsNewFeed.Release>, lastSeen: String, current: String, cap: Int = 4) =
        WhatsNewRules.unseen(WhatsNewFeed(feed), v(lastSeen), v(current), cap)

    private val WhatsNewContent?.titles get() = this?.items?.map { it.title.en }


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
        val content = unseen(listOf(release("1.2.0", listOf("old")), release("1.3.0", listOf("new1", "new2"))), "1.1.0", "1.3.0")
        assertEquals("1.3.0", content?.version)
        assertEquals(listOf("new1", "new2", "old"), content.titles)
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
        val json = """{"releases":[{"version":"1.2.0","platforms":["android"],"items":[{"icon":"locate","title":{"ro":"a","en":"b"},"body":{"ro":"c","en":"d"}}]}]}"""
        assertEquals("b", WhatsNewFeed.decode(json).releases.first().items.first().title.en)
        assertEquals(WhatsNewFeed(emptyList()), WhatsNewFeed.decode("not json"))
    }

    private val gift = PlusAccess.Gift(Instant.parse("2027-03-07T22:00:00Z"))
    private val yearly = PlusAccess.Subscribed(PlusPlan.YEARLY, until = null, renews = true, inGrace = false)

    /** Shaped like 1.3's items: graphics, tabs, chips, actions, Android overrides and the after-gift copy. */
    private val itemsJson = """
        {"releases":[{"version":"1.3.0","platforms":["ios","android"],"items":[
          {"icon":"widget","graphic":"homeScreen","tab":{"ro":"Busu+","en":"Busu+"},"chip":"gift",
           "title":{"ro":"cadou","en":"gift"},"body":{"ro":"cadou","en":"gift body"},"action":"addWidget",
           "android":{"afterGift":{"title":{"ro":"aici android","en":"android here"},"body":{"ro":"aici","en":"android here body"}}},
           "afterGift":{"title":{"ro":"aici","en":"here"},"body":{"ro":"aici","en":"here body"},"action":"paywall"}},
          {"icon":"notification","graphic":"lockScreen","tab":{"ro":"Ecran de blocare","en":"Lock Screen"},"chip":"inPlus",
           "title":{"ro":"ios","en":"ios"},"body":{"ro":"ios","en":"ios body"},
           "android":{"title":{"ro":"android","en":"android"},"body":{"ro":"android","en":"android body"},
             "tab":{"ro":"Ecran de blocare","en":"Lock screen"},
             "afterGift":{"title":{"ro":"android plătit","en":"android paid"},"body":{"ro":"parte","en":"It’s part of Busu+"}}},
           "afterGift":{"title":{"ro":"plătit","en":"paid"},"body":{"ro":"plătit","en":"paid body"}}},
          {"icon":"stop","graphic":"station","tab":{"ro":"Stații","en":"Stations"},"title":{"ro":"stații","en":"stations"},
           "body":{"ro":"s","en":"s"},"action":"findStation"}
        ]}]}
    """.trimIndent()

    private val items get() = WhatsNewFeed.decode(itemsJson).releases.single().items

    private fun pages(variant: WhatsNewVariant, canSell: Boolean = true) = items.map { it.resolved(variant, canSell) }

    @Test
    fun theGiftReadsTheGiftCopyAndAndroidsWording() {
        val (busu, lock, stations) = pages(WhatsNewVariant.GIFT)
        assertEquals("gift", busu.title.en)
        assertEquals("gift body", busu.body.en)
        assertEquals("Busu+", busu.tab.en)
        assertEquals(WhatsNewChip.GIFT, busu.chip)
        assertEquals(WhatsNewAction.ADD_WIDGET, busu.action)
        assertEquals("android", lock.title.en)
        assertEquals("android body", lock.body.en)
        assertEquals(WhatsNewChip.IN_PLUS, lock.chip)
        assertEquals("Lock screen", lock.tab.en)
        assertEquals("stations", stations.title.en)
        assertEquals(WhatsNewAction.FIND_STATION, stations.action)
        assertNull(stations.chip)
    }

    @Test
    fun afterTheGiftItReadsTheAfterGiftCopyAndSellsThePlans() {
        val (busu, lock, stations) = pages(WhatsNewVariant.AFTER_GIFT)
        assertEquals("android here", busu.title.en)
        assertNull(busu.chip)
        assertEquals(WhatsNewAction.PAYWALL, busu.action)
        assertEquals("android paid", lock.title.en)
        assertEquals("It’s part of Busu+", lock.body.en)
        assertNull(lock.chip)
        assertEquals("Lock screen", lock.tab.en)
        assertEquals("stations", stations.title.en)
    }

    @Test
    fun aBuyerReadsTheAfterGiftCopyAndAddsAWidget() {
        val (busu, lock) = pages(WhatsNewVariant.BOUGHT)
        assertEquals("android here", busu.title.en)
        assertEquals(WhatsNewAction.ADD_WIDGET, busu.action)
        assertEquals(listOf(null, null, null), pages(WhatsNewVariant.BOUGHT).map { it.chip })
        assertEquals("android paid", lock.title.en)
    }

    @Test
    fun withoutAStoreSeePlansBecomesAddAWidget() {
        assertEquals(WhatsNewAction.ADD_WIDGET, pages(WhatsNewVariant.AFTER_GIFT, canSell = false).first().action)
    }

    @Test
    fun anAfterGiftCopyWithoutAndroidsFallsBackToTheShared() {
        val json = """{"icon":"widget","title":{"ro":"a","en":"a"},"body":{"ro":"b","en":"b"},
            "android":{"title":{"ro":"android","en":"android"},"body":{"ro":"c","en":"c"}},
            "afterGift":{"title":{"ro":"after","en":"after"},"body":{"ro":"d","en":"d"}}}"""
        val item = WhatsNewFeed.decode("""{"releases":[{"version":"1.3.0","platforms":["android"],"items":[$json]}]}""")
            .releases.single().items.single()
        assertEquals("android", item.resolved(WhatsNewVariant.GIFT).title.en)
        assertEquals("after", item.resolved(WhatsNewVariant.AFTER_GIFT).title.en)
        assertEquals("after", item.resolved(WhatsNewVariant.BOUGHT).title.en)
    }

    @Test
    fun aLegacyItemIsTabbedByItsTitle() {
        val page = item("Bigger stops").resolved(WhatsNewVariant.GIFT)
        assertEquals("Bigger stops", page.tab.en)
        assertNull(page.graphic)
        assertNull(page.chip)
        assertNull(page.action)
        assertEquals("legacy", page.event)
    }

    @Test
    fun theTitleLeadsTheDescription() {
        assertEquals("Busu+ is already on.", leadOf("Busu+ is already on"))
        assertEquals("Ready?", leadOf("Ready?"))
    }

    @Test
    fun theVariantFollowsAccess() {
        val now = Instant.parse("2027-01-10T10:00:00Z")
        assertEquals(WhatsNewVariant.GIFT, WhatsNewVariant.of(gift, now))
        assertEquals(WhatsNewVariant.AFTER_GIFT, WhatsNewVariant.of(gift, Instant.parse("2027-03-08T00:00:00Z")))
        assertEquals(WhatsNewVariant.AFTER_GIFT, WhatsNewVariant.of(PlusAccess.Free, now))
        assertEquals(WhatsNewVariant.BOUGHT, WhatsNewVariant.of(yearly, now))
        assertEquals(WhatsNewVariant.BOUGHT, WhatsNewVariant.of(PlusAccess.Lifetime, now))
    }

    @Test
    fun theBundledFeedDecodes() {
        val feed = WhatsNewFeed.decode(File("src/main/assets/whats-new.json").readText())
        val release = feed.releases.first { it.version == "1.3.0" }
        assertEquals(listOf("homeScreen", "lockScreen", "station", "timetable"), release.items.map { it.graphic })
        val gift = release.items.map { it.resolved(WhatsNewVariant.GIFT) }
        val after = release.items.map { it.resolved(WhatsNewVariant.AFTER_GIFT) }
        assertEquals("Lock screen", gift[1].tab.en)
        assertTrue(after[1].body.en.startsWith("It’s part of Busu+."))
        assertTrue(after[1].body.en.contains("live notification"))
        val bought = release.items.map { it.resolved(WhatsNewVariant.BOUGHT) }
        for (page in listOf(after[0], bought[0])) {
            assertEquals("Busu+ is here", page.title.en)
            assertTrue(page.body.en.startsWith("Widgets and the lock screen show"))
        }
        assertTrue(gift[0].body.ro.startsWith("N\u2011ai nimic de făcut"))
    }
}
