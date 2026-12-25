package com.mihaicrisan.busucluj.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LoadState { IDLE, LOADING, LOADED, FAILED }

/**
 * One load in flight per resource: every caller (activity start, reconnect, a
 * retry button) joins the pending one. It runs in [scope], so a caller that goes
 * away doesn't cancel it for the others.
 */
class SharedLoad(private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(LoadState.IDLE)
    val state: StateFlow<LoadState> = _state.asStateFlow()

    private var pending: Deferred<Unit>? = null

    /** Starts [load] unless one is already running, then waits for it. [load] answers whether it succeeded. */
    suspend fun run(load: suspend () -> Boolean) {
        val current = synchronized(this) {
            pending?.takeIf { it.isActive } ?: start(load).also { pending = it }
        }
        current.await()
    }

    /** Waits for the load in flight, if any, however it ends, without starting one. */
    suspend fun settle() {
        synchronized(this) { pending }?.join()
    }

    private fun start(load: suspend () -> Boolean): Deferred<Unit> {
        _state.value = LoadState.LOADING
        return scope.async {
            var loaded = false
            try {
                loaded = load()
            } finally {
                _state.value = if (loaded) LoadState.LOADED else LoadState.FAILED
            }
        }
    }
}
