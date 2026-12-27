package com.example

import com.example.util.NetworkMonitor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveInternetPolicyTest {

    @Test
    fun validatedInternet_requiresBothInternetAndValidatedCapabilities() {
        assertTrue(NetworkMonitor.hasValidatedInternet(hasInternetCapability = true, hasValidatedCapability = true))
        assertFalse(NetworkMonitor.hasValidatedInternet(hasInternetCapability = true, hasValidatedCapability = false))
        assertFalse(NetworkMonitor.hasValidatedInternet(hasInternetCapability = false, hasValidatedCapability = true))
        assertFalse(NetworkMonitor.hasValidatedInternet(hasInternetCapability = false, hasValidatedCapability = false))
    }

    @Test
    fun fallbackProbe_runsOnlyWhenInternetCapabilityPresentWithoutValidated() {
        assertTrue(NetworkMonitor.shouldRunFallbackProbe(hasInternetCapability = true, hasValidatedCapability = false))
        assertFalse(NetworkMonitor.shouldRunFallbackProbe(hasInternetCapability = true, hasValidatedCapability = true))
        assertFalse(NetworkMonitor.shouldRunFallbackProbe(hasInternetCapability = false, hasValidatedCapability = false))
    }

    @Test
    fun http204Probe_acceptsOnlyStrict204NoContent() {
        assertTrue(NetworkMonitor.isHttp204Active(204))
        assertFalse(NetworkMonitor.isHttp204Active(200))
        assertFalse(NetworkMonitor.isHttp204Active(302))
        assertFalse(NetworkMonitor.isHttp204Active(404))
        assertEquals(1_200L, NetworkMonitor.ACTIVE_INTERNET_LOST_DEBOUNCE_MS)
        assertEquals(3_500, NetworkMonitor.PROBE_TIMEOUT_MS)
    }
}
