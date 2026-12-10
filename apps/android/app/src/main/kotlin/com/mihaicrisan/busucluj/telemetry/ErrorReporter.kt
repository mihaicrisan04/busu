package com.mihaicrisan.busucluj.telemetry

import com.mihaicrisan.busucluj.data.convex.ReadTimeoutException
import com.mihaicrisan.busucluj.data.convex.isDroppedChannel
import dev.convex.android.ClientException
import dev.convex.android.ConvexError
import dev.convex.android.InternalError
import dev.convex.android.ServerError
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.SerializationException

enum class ErrorCategory { TRANSPORT, DECODE, SERVER, STORAGE }

/** The SDK raises [InternalError] for both a dropped connection and a reply it couldn't decode;
 *  only the first carries the native [ClientException]. */
fun errorCategory(error: Throwable): ErrorCategory = when (error) {
    is SerializationException -> ErrorCategory.DECODE
    is InternalError -> if (error.causes().any { it is ClientException }) ErrorCategory.TRANSPORT else ErrorCategory.DECODE
    is ServerError if error.isDroppedChannel -> ErrorCategory.TRANSPORT
    is ClientException.InternalException, is ReadTimeoutException, is IOException -> ErrorCategory.TRANSPORT
    is ClientException, is ServerError, is ConvexError -> ErrorCategory.SERVER
    else -> ErrorCategory.STORAGE
}

private fun Throwable.causes() = generateSequence(cause) { it.cause }

/**
 * Sends each failure once per launch, context and category, so a load that keeps
 * failing offline can't burn the error quota and a transport outage can't hide a
 * later decode or storage bug. A transport failure while the app can't reach the
 * network (no network, or out of sight in the background) says nothing about the
 * backend and isn't sent. A slot is only taken when the error is actually sent.
 */
class ErrorReporter(
    private val isEnabled: () -> Boolean,
    private val canReachNetwork: () -> Boolean,
    private val capture: (Throwable, context: String, ErrorCategory) -> Unit,
) {
    private val sent = ConcurrentHashMap.newKeySet<Pair<String, ErrorCategory>>()

    fun report(error: Throwable, context: String) {
        if (error is CancellationException || !isEnabled()) return
        val category = errorCategory(error)
        if (category == ErrorCategory.TRANSPORT && !canReachNetwork()) return
        if (sent.add(context to category)) capture(error, context, category)
    }
}
