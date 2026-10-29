package com.mihaicrisan.busucluj.data.convex

import kotlin.reflect.KType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext

/** Map equality ignores entry order, so the same args in any order are the same read. */
internal data class ReadKey(val name: String, val args: Map<String, Any?>, val type: KType)

/**
 * One native call per distinct read while it's pending. The Convex core can't
 * cancel an action and replays it on reconnect, so a caller that gave up at the
 * deadline leaves its call running and the next caller joins it instead of piling
 * another one onto a backend that isn't answering.
 */
internal class InFlightReads(private val scope: CoroutineScope) {
    private val calls = mutableMapOf<ReadKey, Deferred<*>>()

    val count: Int get() = synchronized(calls) { calls.size }

    /** Runs on the caller's dispatcher but lives in [scope], so no caller's cancellation reaches it. */
    suspend fun <T> call(key: ReadKey, operation: suspend () -> T): Deferred<T> {
        val context = currentCoroutineContext().minusKey(Job)
        val call = synchronized(calls) {
            @Suppress("UNCHECKED_CAST")
            (calls[key] as Deferred<T>?)?.takeUnless { it.isCompleted }
                ?: scope.async(context, CoroutineStart.LAZY) { operation() }.also { started ->
                    calls[key] = started
                    started.invokeOnCompletion { synchronized(calls) { calls.remove(key, started) } }
                }
        }
        call.start()
        return call
    }
}
