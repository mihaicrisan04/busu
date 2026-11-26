package com.mihaicrisan.busucluj.plus

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mihaicrisan.busucluj.BuildConfig
import com.mihaicrisan.busucluj.devtools.PlusDebug
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import com.revenuecat.purchases.CacheFetchPolicy
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.EntitlementInfo
import com.revenuecat.purchases.LogLevel
import com.revenuecat.purchases.Package
import com.revenuecat.purchases.PackageType
import com.revenuecat.purchases.PurchaseParams
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.PurchasesConfiguration
import com.revenuecat.purchases.PurchasesErrorCode
import com.revenuecat.purchases.PurchasesException
import com.revenuecat.purchases.PurchasesTransactionException
import com.revenuecat.purchases.awaitCustomerInfo
import com.revenuecat.purchases.awaitOfferings
import com.revenuecat.purchases.awaitPurchase
import com.revenuecat.purchases.awaitRestore
import com.revenuecat.purchases.interfaces.UpdatedCustomerInfoListener
import com.posthog.PostHog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

private val Context.plusStore by preferencesDataStore(name = "plus")
private val ENTITLEMENT = stringPreferencesKey("entitlement")

/** A Busu+ option with the store's price; [PlusOffer] words it in the app's language. */
data class PlusProduct(val plan: PlusPlan, val priceMicros: Long, val currencyCode: String)

/** What the paywall needs from the store, so a debug build can pretend and a test can stand in. */
interface PlusPurchases {
    enum class PurchaseOutcome { PURCHASED, CANCELLED, PENDING, FAILED }

    enum class RestoreOutcome { RESTORED, NOTHING_TO_RESTORE, FAILED }

    /** Asks the store for its products again when the last try came back empty. */
    suspend fun loadMissingProducts()

    suspend fun purchase(activity: Activity, plan: PlusPlan): PurchaseOutcome

    suspend fun restore(): RestoreOutcome
}

/**
 * Busu+ purchases through RevenueCat (BUSU-59). The only file that imports
 * RevenueCat, so swapping to Play Billing stays a one-file change. Without a
 * `REVENUECAT_KEY` the store stays off and access follows the gift alone.
 */
class PlusStore(context: Context, private val scope: CoroutineScope) : PlusPurchases {
    private val app = context.applicationContext
    private val _entitlement = MutableStateFlow<PlusEntitlement?>(null)
    val entitlement: StateFlow<PlusEntitlement?> = _entitlement.asStateFlow()
    private val _products = MutableStateFlow<List<PlusProduct>>(emptyList())
    val products: StateFlow<List<PlusProduct>> = _products.asStateFlow()
    @Volatile private var packages: Map<PlusPlan, Package> = emptyMap()

    /** RevenueCat is configured. */
    val isEnabled = BuildConfig.REVENUECAT_KEY.isNotBlank()

    private val savedLoaded = CompletableDeferred<Unit>()
    private val currentAccess = plusAccess(_entitlement, PlusDebug.forced, PlusDebug.giftEndsAt.map { Plus.giftEndsAt })

    /** Who has Busu+ now. Starts from the gift alone until the saved purchase loads; flips when the gift ends. */
    val access: StateFlow<PlusAccess> = currentAccess.stateIn(scope, SharingStarted.Eagerly, PlusAccess.of(null))

    /**
     * Whether Busu+ things work, for what locks without it: widgets, the live
     * notification and the ways to start it. It waits for the saved purchase, so
     * a cold start never reads a buyer as free, and a saved subscription that
     * looks lapsed (a renewal the store hasn't told us about yet) locks only once
     * the store confirms it.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val entitled: Flow<Boolean> = flow {
        savedLoaded.await()
        emitAll(currentAccess)
    }.mapLatest { access -> access.isEntitled || isLapsedPurchaseStillOn() }.distinctUntilChanged()

    suspend fun isEntitled(): Boolean = entitled.first()

    /** A saved purchase that reads as over: on, unless the store says it ended. Unreachable keeps it on. */
    private suspend fun isLapsedPurchaseStillOn(): Boolean {
        if (_entitlement.value == null || PlusDebug.forced.value != null || !isEnabled) return false
        return confirmedAccess()?.isEntitled != false
    }

    /** RevenueCat's anonymous id, for the backend's Busu+ checks (BUSU-98). */
    val appUserId: String? get() = if (isEnabled) Purchases.sharedInstance.appUserID else null

    init {
        scope.launch {
            try {
                val cached = app.plusStore.data.first()[ENTITLEMENT]
                    ?.let { runCatching { json.decodeFromString<PlusEntitlement>(it) }.getOrNull() }
                if (_entitlement.value == null) _entitlement.value = cached
            } finally {
                savedLoaded.complete(Unit)
            }
        }
        scope.launch { access.collect(Telemetry::registerPlusAccess) }
        if (isEnabled) {
            Purchases.logLevel = LogLevel.WARN
            Purchases.configure(PurchasesConfiguration.Builder(app, BuildConfig.REVENUECAT_KEY).build())
            Purchases.sharedInstance.updatedCustomerInfoListener = UpdatedCustomerInfoListener(::apply)
            scope.launch { loadProducts() }
            // RevenueCat's lifecycle events reach PostHog tied to this install only with consent
            scope.launch {
                Telemetry.enabled.collect { on ->
                    Purchases.sharedInstance.setAttributes(mapOf("\$posthogUserId" to if (on) PostHog.distinctId() else ""))
                }
            }
        }
    }

    override suspend fun loadMissingProducts() {
        if (_products.value.isEmpty()) loadProducts()
    }

    private suspend fun loadProducts() {
        if (!isEnabled) return
        val offering = runCatching { Purchases.sharedInstance.awaitOfferings().current }
            .onFailure { Log.w(TAG, "offerings failed", it) }
            .getOrNull() ?: return
        packages = offering.availablePackages.mapNotNull { pkg -> planOf(pkg)?.let { it to pkg } }.toMap()
        _products.value = PlusPlan.entries.mapNotNull { plan ->
            packages[plan]?.product?.price?.let { PlusProduct(plan, it.amountMicros, it.currencyCode) }
        }
    }

    override suspend fun purchase(activity: Activity, plan: PlusPlan): PlusPurchases.PurchaseOutcome {
        val pkg = packages[plan] ?: return PlusPurchases.PurchaseOutcome.FAILED
        val duringGift = access.value is PlusAccess.Gift
        Telemetry.track(AnalyticsEvent.PurchaseStarted(plan, duringGift))
        return try {
            apply(Purchases.sharedInstance.awaitPurchase(PurchaseParams.Builder(activity, pkg).build()).customerInfo)
            Telemetry.track(AnalyticsEvent.PurchaseCompleted(plan, duringGift))
            PlusPurchases.PurchaseOutcome.PURCHASED
        } catch (e: PurchasesTransactionException) {
            when {
                e.userCancelled -> {
                    Telemetry.track(AnalyticsEvent.PurchaseCancelled(plan, duringGift))
                    PlusPurchases.PurchaseOutcome.CANCELLED
                }
                e.code == PurchasesErrorCode.PaymentPendingError -> PlusPurchases.PurchaseOutcome.PENDING
                else -> {
                    Telemetry.track(AnalyticsEvent.PurchaseFailed(plan, duringGift))
                    PlusPurchases.PurchaseOutcome.FAILED
                }
            }
        }
    }

    override suspend fun restore(): PlusPurchases.RestoreOutcome {
        if (!isEnabled) return PlusPurchases.RestoreOutcome.FAILED
        val info = try {
            Purchases.sharedInstance.awaitRestore()
        } catch (e: PurchasesException) {
            Log.w(TAG, "restore failed", e)
            return PlusPurchases.RestoreOutcome.FAILED
        }
        apply(info)
        if (_entitlement.value == null) return PlusPurchases.RestoreOutcome.NOTHING_TO_RESTORE
        Telemetry.track(AnalyticsEvent.RestoreSucceeded)
        return PlusPurchases.RestoreOutcome.RESTORED
    }

    /**
     * Access as the store reports it right now; null when the store can't be
     * reached, so nothing is taken away on the saved copy alone.
     */
    suspend fun confirmedAccess(): PlusAccess? {
        if (PlusDebug.forced.value != null || !isEnabled) return access.value
        val info = try {
            Purchases.sharedInstance.awaitCustomerInfo(CacheFetchPolicy.FETCH_CURRENT)
        } catch (e: PurchasesException) {
            Log.w(TAG, "customer info failed", e)
            return null
        }
        apply(info)
        return PlusAccess.of(_entitlement.value)
    }

    private fun apply(info: CustomerInfo) {
        val next = entitlementOf(info.entitlements[Plus.ENTITLEMENT])
        if (next == _entitlement.value) return
        _entitlement.value = next
        scope.launch {
            app.plusStore.edit { prefs ->
                next?.let { prefs[ENTITLEMENT] = json.encodeToString(it) } ?: prefs.remove(ENTITLEMENT)
            }
        }
    }

    private fun entitlementOf(info: EntitlementInfo?): PlusEntitlement? {
        if (info == null || !info.isActive) return null
        val plan = when {
            info.expirationDate == null -> PlusPlan.LIFETIME
            info.productIdentifier.endsWith("yearly") -> PlusPlan.YEARLY
            else -> PlusPlan.MONTHLY
        }
        return PlusEntitlement(plan, info.expirationDate?.time, info.willRenew, info.billingIssueDetectedAt != null)
    }

    private fun planOf(pkg: Package): PlusPlan? = when (pkg.packageType) {
        PackageType.ANNUAL -> PlusPlan.YEARLY
        PackageType.MONTHLY -> PlusPlan.MONTHLY
        PackageType.LIFETIME -> PlusPlan.LIFETIME
        else -> null
    }

    private companion object {
        const val TAG = "PlusStore"
        val json = Json { ignoreUnknownKeys = true }
    }
}
