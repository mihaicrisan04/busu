package com.mihaicrisan.busucluj.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ConvexSdkVersionTest {
    /**
     * ConvexConnection times stuck attempts by how convex-rs waits and reports, which no type checks.
     * If it stopped reporting failed attempts, phones would try about 4 times as often against a server
     * that is down. Re-read web_socket_manager.rs and worker.rs of the new version, then change this.
     */
    @Test
    fun `the SDK is the one ConvexConnection was timed against`() {
        assertEquals("0.9.0", dev.convex.android.BuildConfig.LIBRARY_VERSION)
    }
}
