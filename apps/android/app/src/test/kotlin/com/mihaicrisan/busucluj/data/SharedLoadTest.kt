package com.mihaicrisan.busucluj.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SharedLoadTest {
    @Test
    fun `callers join the load in flight and its state follows the outcome`() = runTest {
        val load = SharedLoad(backgroundScope)
        val gate = CompletableDeferred<Boolean>()
        var runs = 0
        repeat(3) { launch { load.run { runs++; gate.await() } } }
        runCurrent()
        assertEquals(LoadState.LOADING, load.state.value)
        gate.complete(false)
        runCurrent()
        assertEquals(1, runs)
        assertEquals(LoadState.FAILED, load.state.value)

        load.run { runs++; true }
        assertEquals(2, runs)
        assertEquals(LoadState.LOADED, load.state.value)
    }
}
