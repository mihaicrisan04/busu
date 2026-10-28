package com.mihaicrisan.busucluj.devtools

import android.content.Context
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import com.mihaicrisan.busucluj.data.StateOverride
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Release builds carry no developer tools: no overrides, no Settings section, no gallery. */
object DebugOverrides {
    val state: StateFlow<StateOverride> = MutableStateFlow(StateOverride())

    @Suppress("UNUSED_PARAMETER")
    fun install(context: Context) = Unit
}

@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter")
internal fun LazyListScope.developerSection(onOpenGallery: () -> Unit, onClose: () -> Unit) = Unit

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun StateGalleryPage(onBack: () -> Unit) = Unit
