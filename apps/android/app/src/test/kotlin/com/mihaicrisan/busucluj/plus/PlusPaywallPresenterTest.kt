package com.mihaicrisan.busucluj.plus

import android.app.Activity
import com.mihaicrisan.busucluj.plus.PlusPurchases.PurchaseOutcome
import com.mihaicrisan.busucluj.plus.PlusPurchases.RestoreOutcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlusPaywallPresenterTest {
    /** A store whose answers the test gives when it's ready, like Play does after the bank app. */
    private class Store : PlusPurchases {
        var productLoads = 0
        var restores = 0
        val purchase = CompletableDeferred<PurchaseOutcome>()
        val restore = CompletableDeferred<RestoreOutcome>()

        override suspend fun loadMissingProducts() {
            productLoads++
        }

        override suspend fun purchase(activity: Activity, plan: PlusPlan) = purchase.await()

        override suspend fun restore(): RestoreOutcome {
            restores++
            return restore.await()
        }
    }

    private val store = Store()
    private val presenter = PlusPaywallPresenter(store, CoroutineScope(Dispatchers.Unconfined), isAvailable = true)

    /** What a screen does when it's drawn: reads the presenter's model and works in its own scope. */
    private class Screen(presenter: PlusPaywallPresenter) {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val model = presenter.model.value!!

        fun destroy() = scope.cancel()
    }

    @Test
    fun `the model and its phase survive a new screen instance`() {
        presenter.present(PaywallTrigger.SETTINGS)
        val first = Screen(presenter)
        first.model.purchase(Activity(), PlusPlan.LIFETIME, PlusAccess.Free)
        assertEquals(PaywallPhase.Purchasing(PlusPlan.LIFETIME), first.model.phase)

        // the activity is recreated while the bank app is in front
        first.destroy()
        val second = Screen(presenter)
        assertSame(first.model, second.model)
        assertEquals(PaywallPhase.Purchasing(PlusPlan.LIFETIME), second.model.phase)

        store.purchase.complete(PurchaseOutcome.PURCHASED)
        assertEquals(PaywallPhase.Thanks(PlusPlan.LIFETIME), second.model.phase)

        // and again on the thank-you
        second.destroy()
        assertEquals(PaywallPhase.Thanks(PlusPlan.LIFETIME), Screen(presenter).model.phase)
    }

    @Test
    fun `Lifetime over a renewing subscription says the renewal ends, over a lapsing one it doesn't`() {
        val yearly = PlusAccess.Subscribed(PlusPlan.YEARLY, until = null, renews = true, inGrace = false)
        store.purchase.complete(PurchaseOutcome.PURCHASED)
        fun thanksAfterLifetime(over: PlusAccess): PaywallPhase {
            val model = presenter.present(PaywallTrigger.SETTINGS)!!
            model.purchase(Activity(), PlusPlan.LIFETIME, over)
            presenter.dismiss()
            return model.phase
        }
        assertEquals(PaywallPhase.Thanks(PlusPlan.LIFETIME, endsRenewal = true), thanksAfterLifetime(yearly))
        assertEquals(PaywallPhase.Thanks(PlusPlan.LIFETIME), thanksAfterLifetime(yearly.copy(renews = false)))
        assertEquals(PaywallPhase.Thanks(PlusPlan.LIFETIME), thanksAfterLifetime(PlusAccess.Free))
    }

    @Test
    fun `a second request leaves the paywall that's up alone`() {
        val first = presenter.present(PaywallTrigger.SETTINGS)
        assertNull(presenter.present(PaywallTrigger.DEEP_LINK, PlusPlan.LIFETIME))
        assertSame(first, presenter.model.value)
    }

    @Test
    fun `dismissing ends the showing and the next one starts on the plans`() {
        presenter.present(PaywallTrigger.SETTINGS, phase = PaywallPhase.Thanks(PlusPlan.YEARLY))
        presenter.dismiss()
        assertNull(presenter.model.value)
        assertEquals(PaywallPhase.Plans, presenter.present(PaywallTrigger.SETTINGS)?.phase)
    }

    @Test
    fun `every showing asks the store for products it's missing`() {
        presenter.present(PaywallTrigger.SETTINGS)
        presenter.dismiss()
        presenter.present(PaywallTrigger.SETTINGS)
        assertEquals(2, store.productLoads)
    }

    @Test
    fun `the paywall opens on your station unless a way in names its slide`() {
        assertEquals(PlusSlide.STATION, presenter.present(PaywallTrigger.SETTINGS)?.openingSlide)
        presenter.dismiss()
        assertEquals(PlusSlide.LOCK_SCREEN, presenter.open(PlusLink.FOLLOW)?.openingSlide)
        presenter.dismiss()
        assertEquals(PlusSlide.LIVE, presenter.open(PlusLink.STATION_WATCH)?.openingSlide)
    }

    @Test
    fun `Busu+ that can't be bought shows no paywall`() {
        val closed = PlusPaywallPresenter(store, CoroutineScope(Dispatchers.Unconfined), isAvailable = false)
        assertNull(closed.present(PaywallTrigger.DEEP_LINK))
        assertNull(closed.model.value)
    }

    @Test
    fun `a failed purchase goes back to the plans with a notice, a cancelled one without`() {
        val model = presenter.present(PaywallTrigger.SETTINGS)!!
        model.purchase(Activity(), PlusPlan.YEARLY, PlusAccess.Free)
        store.purchase.complete(PurchaseOutcome.FAILED)
        assertEquals(PaywallPhase.Plans, model.phase)
        assertEquals(PaywallNotice.PURCHASE_FAILED, model.notice)
    }

    @Test
    fun `a restore that can't reach the store says so, not that there's nothing to restore`() {
        val model = presenter.present(PaywallTrigger.SETTINGS)!!
        model.restore()
        store.restore.complete(RestoreOutcome.FAILED)
        assertEquals(PaywallNotice.RESTORE_FAILED, model.notice)
        assertFalse(model.isRestoring)
    }

    @Test
    fun `a second tap on Restore while the first is out does nothing`() {
        val model = presenter.present(PaywallTrigger.SETTINGS)!!
        model.restore()
        model.restore()
        assertTrue(model.isBusy)
        model.purchase(Activity(), PlusPlan.YEARLY, PlusAccess.Free)
        assertEquals(PaywallPhase.Plans, model.phase)
        assertEquals(1, store.restores)

        store.restore.complete(RestoreOutcome.NOTHING_TO_RESTORE)
        assertEquals(PaywallNotice.NOTHING_TO_RESTORE, model.notice)
    }
}
