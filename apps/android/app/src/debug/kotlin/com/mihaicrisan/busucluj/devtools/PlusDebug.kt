package com.mihaicrisan.busucluj.devtools

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.feature.settings.BackButton
import com.mihaicrisan.busucluj.feature.settings.section
import android.app.Activity
import androidx.activity.compose.LocalActivity
import com.mihaicrisan.busucluj.plus.PaywallPhase
import com.mihaicrisan.busucluj.plus.PaywallTrigger
import com.mihaicrisan.busucluj.plus.PlusPaywallPresenter
import com.mihaicrisan.busucluj.plus.PlusPlan
import com.mihaicrisan.busucluj.plus.PlusProduct
import com.mihaicrisan.busucluj.plus.PlusPurchases
import com.mihaicrisan.busucluj.plus.PlusStore
import kotlinx.coroutines.delay
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.BusuApplication
import com.mihaicrisan.busucluj.feature.settings.SettingsGroup
import com.mihaicrisan.busucluj.feature.settings.SettingsRow
import com.mihaicrisan.busucluj.plus.Plus
import com.mihaicrisan.busucluj.plus.PlusAccess
import com.mihaicrisan.busucluj.plus.PlusForced
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A forced Busu+ access state and an earlier or later gift end, persisted. Twin of iOS `PlusDebugOverride`. */
object PlusDebug {
    private const val FORCED = "forced"
    private const val GIFT_ENDS_AT = "giftEndsAt"

    private var prefs: SharedPreferences? = null
    private val _forced = MutableStateFlow<PlusForced?>(null)
    val forced: StateFlow<PlusForced?> = _forced.asStateFlow()
    private val _giftEndsAt = MutableStateFlow<Instant?>(null)
    val giftEndsAt: StateFlow<Instant?> = _giftEndsAt.asStateFlow()

    fun install(context: Context) {
        prefs = context.getSharedPreferences("debug.plus", Context.MODE_PRIVATE).also { stored ->
            _forced.value = stored.getString(FORCED, null)?.let { name -> PlusForced.entries.firstOrNull { it.name == name } }
            _giftEndsAt.value = stored.getLong(GIFT_ENDS_AT, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        }
    }

    fun force(value: PlusForced?) {
        _forced.value = value
        prefs?.edit { if (value != null) putString(FORCED, value.name) else remove(FORCED) }
    }

    fun moveGiftEnd(value: Instant?) {
        _giftEndsAt.value = value
        prefs?.edit { if (value != null) putLong(GIFT_ENDS_AT, value.toEpochMilli()) else remove(GIFT_ENDS_AT) }
    }

    /** The mockup prices, shown while there's no RevenueCat key so the paywall can be laid out and tried. */
    fun placeholderProducts(): List<PlusProduct> = listOf(
        PlusProduct(PlusPlan.MONTHLY, 9_990_000, "RON"),
        PlusProduct(PlusPlan.YEARLY, 49_990_000, "RON"),
        PlusProduct(PlusPlan.LIFETIME, 249_990_000, "RON"),
    )

    /** The store with a RevenueCat key; without one Continue pretends to buy and forces that access. */
    fun purchases(store: PlusStore): PlusPurchases = if (store.isEnabled) store else PretendPurchases()
}

/** Stands in for the store: [buys] forces the bought plan's access, otherwise the purchase backs out like a cancel. */
private class PretendPurchases(private val millis: Long = 1_500, private val buys: Boolean = true) : PlusPurchases {
    override suspend fun loadMissingProducts() = Unit

    override suspend fun purchase(activity: Activity, plan: PlusPlan): PlusPurchases.PurchaseOutcome {
        delay(millis)
        if (!buys) return PlusPurchases.PurchaseOutcome.CANCELLED
        PlusDebug.force(
            when (plan) {
                PlusPlan.MONTHLY -> PlusForced.MONTHLY
                PlusPlan.YEARLY -> PlusForced.YEARLY
                PlusPlan.LIFETIME -> PlusForced.LIFETIME
            },
        )
        return PlusPurchases.PurchaseOutcome.PURCHASED
    }

    /** Finds the forced access when it's a bought one. */
    override suspend fun restore(): PlusPurchases.RestoreOutcome =
        if (PlusDebug.forced.value?.access()?.hasPurchase == true) {
            PlusPurchases.RestoreOutcome.RESTORED
        } else {
            PlusPurchases.RestoreOutcome.NOTHING_TO_RESTORE
        }
}

/** A paywall state Settings → Developer opens the screen straight into. */
private enum class PaywallPreset(val label: String) {
    FREE("Default (no gift)"),
    GIFT("During the gift"),
    PURCHASING("Purchasing (3 s, then back)"),
    THANKS_YEARLY("Thank-you, yearly"),
    THANKS_LIFETIME("Thank-you, Lifetime"),
    THANKS_LIFETIME_OVER_SUBSCRIPTION("Thank-you, Lifetime over a subscription"),
    ;

    fun present(paywall: PlusPaywallPresenter, activity: Activity?) {
        val trigger = PaywallTrigger.SETTINGS
        when (this) {
            FREE -> paywall.present(trigger, giftEnd = { null })
            GIFT -> paywall.present(trigger, giftEnd = { Plus.giftEndsAt })
            PURCHASING -> activity?.let {
                paywall.present(trigger, purchases = PretendPurchases(millis = 3_000, buys = false))
                    ?.purchase(it, PlusPlan.YEARLY, PlusAccess.Free)
            }
            THANKS_YEARLY -> paywall.present(trigger, phase = PaywallPhase.Thanks(PlusPlan.YEARLY))
            THANKS_LIFETIME -> paywall.present(trigger, phase = PaywallPhase.Thanks(PlusPlan.LIFETIME))
            THANKS_LIFETIME_OVER_SUBSCRIPTION ->
                paywall.present(trigger, phase = PaywallPhase.Thanks(PlusPlan.LIFETIME, endsRenewal = true))
        }
    }
}

/**
 * Settings → Developer → Busu+ paywall: the paywall in any state, what the
 * store knows, a forced access state and the gift end. Twin of iOS `PlusDevView`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlusDevPage(onBack: () -> Unit) {
    val paywall = (LocalContext.current.applicationContext as BusuApplication).graph.paywall
    val activity = LocalActivity.current
    Scaffold(
        containerColor = Busu.colors.screen,
        topBar = {
            TopAppBar(
                title = { Text("Busu+ paywall") },
                navigationIcon = { BackButton(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Busu.colors.screen),
            )
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            section(
                R.string.devtools_plus_paywall,
                footer = {
                    Text(
                        "No RevenueCat key: Continue pretends to buy and forces that access, and Restore finds a forced " +
                            "purchase. Force Busu+ access → Off undoes it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            ) {
                PaywallPreset.entries.forEach { preset ->
                    row { SettingsRow(icon = DevIcons.Lock, title = preset.label, onClick = { preset.present(paywall, activity) }) }
                }
            }
            section(R.string.devtools_plus_access) { plusDevRows() }
        }
    }
}

private val GiftEnds = listOf<Pair<String, () -> Instant?>>(
    "Shipping date" to { null },
    "In 5 days" to { Instant.now() + Duration.ofDays(5) },
    "Ended yesterday" to { Instant.now() - Duration.ofDays(1) },
)

private val dateTime = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm").withZone(ZoneId.systemDefault())

private fun SettingsGroup.plusDevRows() {
    row { PlusStateRow() }
    row {
        val forced by PlusDebug.forced.collectAsStateWithLifecycle()
        MenuRow(
            title = "Force Busu+ access",
            subtitle = "Everything that reads PlusStore.access sees this state.",
            value = forced?.label ?: "Off (real)",
            options = listOf<Pair<String, () -> Unit>>("Off (real)" to { PlusDebug.force(null) }) +
                PlusForced.entries.map { it.label to { PlusDebug.force(it) } },
        )
    }
    row {
        val moved by PlusDebug.giftEndsAt.collectAsStateWithLifecycle()
        MenuRow(
            title = "Busu+ gift ends",
            subtitle = dateTime.format(moved ?: Plus.SHIPPING_GIFT_ENDS_AT),
            value = if (moved == null) "Shipping" else "Moved",
            options = GiftEnds.map { (label, at) -> label to { PlusDebug.moveGiftEnd(at()) } },
        )
    }
}

@Composable
private fun PlusStateRow() {
    val store = (LocalContext.current.applicationContext as BusuApplication).graph.plus
    val access by store.access.collectAsStateWithLifecycle()
    val products by store.products.collectAsStateWithLifecycle()
    val revenueCat = if (store.isEnabled) "RevenueCat on, ${store.appUserId}" else "RevenueCat off (no REVENUECAT_KEY)"
    SettingsRow(
        icon = DevIcons.Lock,
        title = "Busu+: ${describe(access)}",
        subtitle = listOf(revenueCat, products.joinToString { "${it.plan.value} ${it.priceMicros / 1_000_000.0} ${it.currencyCode}" })
            .filter { it.isNotBlank() }
            .joinToString("\n"),
    )
}

private fun describe(access: PlusAccess): String = when (access) {
    PlusAccess.Lifetime -> "lifetime"
    is PlusAccess.Subscribed -> buildString {
        append("${access.plan.value} until ${access.until?.let(dateTime::format) ?: "?"}")
        if (access.renews) append(", renews")
        if (access.inGrace) append(", in grace")
    }
    is PlusAccess.Gift -> "gift until ${dateTime.format(access.until)}"
    PlusAccess.Free -> "free"
}

@Composable
private fun MenuRow(title: String, subtitle: String, value: String, options: List<Pair<String, () -> Unit>>) {
    var expanded by remember { mutableStateOf(false) }
    SettingsRow(
        icon = DevIcons.Lock,
        title = title,
        subtitle = subtitle,
        onClick = { expanded = true },
        trailingContent = {
            Box {
                Text(value, style = MaterialTheme.typography.bodyMedium)
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    options.forEach { (label, select) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                select()
                                expanded = false
                            },
                        )
                    }
                }
            }
        },
    )
}
