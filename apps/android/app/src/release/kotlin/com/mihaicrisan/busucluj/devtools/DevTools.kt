package com.mihaicrisan.busucluj.devtools

import android.content.Context
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.mapbox.maps.CameraState
import com.mapbox.maps.extension.compose.MapState
import com.mapbox.maps.extension.compose.ornaments.scalebar.MapScaleBarScope
import com.mihaicrisan.busucluj.data.StateOverride
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewDemo
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewFeed
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewTuning
import com.mihaicrisan.busucluj.map.cluster.VehicleClusterEngine
import com.mihaicrisan.busucluj.plus.PlusForced
import com.mihaicrisan.busucluj.plus.PlusProduct
import com.mihaicrisan.busucluj.plus.PlusPurchases
import com.mihaicrisan.busucluj.plus.PlusStore
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Release builds carry no developer tools: no overrides, no Developer page, no gallery, no map scale, no What's New knobs. */
object DebugOverrides {
    val state: StateFlow<StateOverride> = MutableStateFlow(StateOverride())

    @Suppress("UNUSED_PARAMETER")
    fun install(context: Context) = Unit
}

@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter")
internal fun LazyListScope.developerRow(onOpen: () -> Unit) = Unit

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun DeveloperPage(
    onBack: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenWhatsNew: () -> Unit,
    onOpenPlus: () -> Unit,
    onCloseSettings: () -> Unit,
) = Unit

/** Busu+ follows the store and the shipping gift date. */
object PlusDebug {
    val forced: StateFlow<PlusForced?> = MutableStateFlow(null)
    val giftEndsAt: StateFlow<Instant?> = MutableStateFlow(null)

    fun placeholderProducts(): List<PlusProduct> = emptyList()

    fun purchases(store: PlusStore): PlusPurchases = store
}

/** The shipping What's New look, untuned, and the real feed. */
object WhatsNewDebug {
    val tuning: StateFlow<WhatsNewTuning> = MutableStateFlow(WhatsNewTuning())

    @Suppress("UNUSED_PARAMETER")
    fun demoFeed(demo: WhatsNewDemo): WhatsNewFeed? = null
}

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun WhatsNewTuneButton(modifier: Modifier) = Unit

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun WhatsNewDevPage(onBack: () -> Unit) = Unit

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun StateGalleryPage(onBack: () -> Unit) = Unit

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun PlusDevPage(onBack: () -> Unit) = Unit

/** The shipping engine, untuned. */
@Composable
internal fun rememberClusterEngine(): VehicleClusterEngine = remember { VehicleClusterEngine() }

@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter")
@Composable
internal fun MapScaleBarScope.MapScaleOverlay(
    mapState: MapState,
    camera: () -> CameraState?,
    engine: VehicleClusterEngine,
    widthDp: Double,
) = Unit
