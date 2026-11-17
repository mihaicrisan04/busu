package com.mihaicrisan.busucluj.plus

import java.io.File
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same cases as iOS `AppIconTests`. */
class AppIconTest {
    private val gift = PlusAccess.Gift(Instant.ofEpochSecond(1_800_000_000))
    private val monthly = PlusAccess.Subscribed(PlusPlan.MONTHLY, null, renews = true, inGrace = false)
    private val yearly = PlusAccess.Subscribed(PlusPlan.YEARLY, null, renews = true, inGrace = false)
    private val inGrace = PlusAccess.Subscribed(PlusPlan.YEARLY, null, renews = false, inGrace = true)
    private val free = PlusAccess.Free
    private val lifetime = PlusAccess.Lifetime

    @Test
    fun `purple is everyone's`() {
        listOf(free, gift, monthly, yearly, lifetime).forEach { assertTrue(AppIcon.PURPLE.isUnlocked(it)) }
    }

    @Test
    fun `dark and green come with Busu+, the gift included`() {
        listOf(AppIcon.DARK, AppIcon.GREEN).forEach { icon ->
            listOf(gift, monthly, yearly, lifetime).forEach { assertTrue(icon.isUnlocked(it)) }
            assertFalse(icon.isUnlocked(free))
        }
    }

    @Test
    fun `gold is only for Lifetime`() {
        assertTrue(AppIcon.GOLD.isUnlocked(lifetime))
        listOf(free, gift, monthly, yearly).forEach { assertFalse(AppIcon.GOLD.isUnlocked(it)) }
    }

    @Test
    fun `a Busu+ icon goes back to purple when access ends`() {
        assertEquals(AppIcon.DARK, AppIcon.DARK.kept(gift))
        assertEquals(AppIcon.GREEN, AppIcon.GREEN.kept(yearly))
        assertEquals(AppIcon.PURPLE, AppIcon.DARK.kept(free))
        assertEquals(AppIcon.PURPLE, AppIcon.GREEN.kept(free))
        assertEquals(AppIcon.PURPLE, AppIcon.PURPLE.kept(free))
    }

    @Test
    fun `a billing problem keeps the icon`() {
        assertEquals(AppIcon.DARK, AppIcon.DARK.kept(inGrace))
    }

    @Test
    fun `gold goes back to purple without Lifetime`() {
        assertEquals(AppIcon.GOLD, AppIcon.GOLD.kept(lifetime))
        listOf(free, gift, monthly, yearly).forEach { assertEquals(AppIcon.PURPLE, AppIcon.GOLD.kept(it)) }
    }

    @Test
    fun `the paywall opens on the plan that unlocks the icon`() {
        assertEquals(PlusPlan.LIFETIME, AppIcon.GOLD.unlockingPlan)
        assertEquals(PlusPlan.YEARLY, AppIcon.DARK.unlockingPlan)
        assertEquals(PlusPlan.YEARLY, AppIcon.GREEN.unlockingPlan)
    }

    @Test
    fun `the system's alias maps back to an icon`() {
        assertEquals(AppIcon.PURPLE, AppIcon.named(null))
        assertEquals(AppIcon.GOLD, AppIcon.named("Gold"))
        assertEquals(AppIcon.PURPLE, AppIcon.named("AnIconFromAnOlderBuild"))
    }

    @Test
    fun `every icon is listed once and the standard one is everyone's`() {
        assertEquals(AppIcon.entries.size, AppIcon.entries.map { it.id }.toSet().size)
        assertEquals(AppIcon.entries.size, AppIcon.entries.map { it.alias }.toSet().size)
        assertEquals(AppIcon.Audience.EVERYONE, AppIcon.STANDARD.audience)
    }

    /**
     * An icon added to [AppIcon] also needs its launcher alias. Only the standard
     * one starts enabled, and the links stay on the activity so they work under any icon.
     */
    @Test
    fun `every icon ships as a launcher alias in the manifest`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val aliases = Regex("""<activity-alias\s+android:name="([^"]+)"[^>]*?android:enabled="(true|false)"[^>]*>(.*?)</activity-alias>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(manifest)
            .toList()
        assertEquals(AppIcon.entries.map { it.component }.toSet(), aliases.map { it.groupValues[1] }.toSet())
        assertEquals(listOf(AppIcon.STANDARD.component), aliases.filter { it.groupValues[2] == "true" }.map { it.groupValues[1] })
        aliases.forEach { alias ->
            assertTrue(alias.groupValues[3].contains("android.intent.category.LAUNCHER"))
            assertFalse("links belong on the activity", alias.groupValues[3].contains("android.intent.action.VIEW"))
        }
        val activity = Regex("""<activity\s+android:name="\.MainActivity".*?</activity>""", RegexOption.DOT_MATCHES_ALL).find(manifest)!!.value
        assertFalse("the launcher entries are the aliases", activity.contains("android.intent.category.LAUNCHER"))
        assertTrue(activity.contains("android.intent.action.VIEW"))
        // a task started from an alias closes when the icon changes: they open the trampoline instead
        assertEquals(aliases.size, Regex("""android:targetActivity="\.LauncherActivity"""").findAll(manifest).count())
    }
}

class AppIconStoreTest {
    private fun store(wearing: AppIcon, access: PlusAccess?) = AppIconStore(wearing, setSystemIcon = {}, confirmedAccess = { access })

    @Test
    fun `a lost subscription puts the purple icon back`() = runTest {
        val store = store(AppIcon.DARK, PlusAccess.Free)
        store.reconcile()
        assertEquals(AppIcon.PURPLE, store.current.value)
    }

    @Test
    fun `an unreachable store keeps the icon`() = runTest {
        val store = store(AppIcon.DARK, access = null)
        store.reconcile()
        assertEquals(AppIcon.DARK, store.current.value)
    }

    @Test
    fun `a subscriber keeps the icon`() = runTest {
        val store = store(AppIcon.GREEN, PlusAccess.Subscribed(PlusPlan.MONTHLY, null, renews = true, inGrace = false))
        store.reconcile()
        assertEquals(AppIcon.GREEN, store.current.value)
    }

    @Test
    fun `Lifetime ending takes the gold icon, a subscription isn't enough for it`() = runTest {
        val store = store(AppIcon.GOLD, PlusAccess.Subscribed(PlusPlan.YEARLY, null, renews = true, inGrace = false))
        store.reconcile()
        assertEquals(AppIcon.PURPLE, store.current.value)
    }

    @Test
    fun `picking an icon wears it`() {
        val worn = mutableListOf<AppIcon>()
        val store = AppIconStore(AppIcon.PURPLE, setSystemIcon = { worn += it }, confirmedAccess = { PlusAccess.Lifetime })
        store.select(AppIcon.GOLD)
        store.select(AppIcon.GOLD)
        assertEquals(AppIcon.GOLD, store.current.value)
        assertEquals(listOf(AppIcon.GOLD), worn)
    }

    @Test
    fun `a failed switch leaves the icon as it was`() {
        val store = AppIconStore(AppIcon.PURPLE, setSystemIcon = { error("refused") }, confirmedAccess = { PlusAccess.Lifetime })
        store.select(AppIcon.GOLD)
        assertEquals(AppIcon.PURPLE, store.current.value)
    }
}
